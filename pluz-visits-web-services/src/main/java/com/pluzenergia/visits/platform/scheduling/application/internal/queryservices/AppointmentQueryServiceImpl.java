package com.pluzenergia.visits.platform.scheduling.application.internal.queryservices;

import com.pluzenergia.visits.platform.scheduling.domain.model.aggregates.Appointment;
import com.pluzenergia.visits.platform.scheduling.domain.model.queries.*;
import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.AppointmentStatus;
import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.AvailabilitySlot;
import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.SuggestedTechnician;
import com.pluzenergia.visits.platform.scheduling.domain.services.AppointmentQueryService;
import com.pluzenergia.visits.platform.scheduling.domain.services.AvailabilityCalculator;
import com.pluzenergia.visits.platform.scheduling.domain.services.TechnicianSuggestionPolicy;
import com.pluzenergia.visits.platform.scheduling.infrastructure.persistence.jpa.repositories.AppointmentRepository;
import com.pluzenergia.visits.platform.shared.domain.exceptions.BusinessRuleViolationException;
import com.pluzenergia.visits.platform.shared.domain.exceptions.ForbiddenOperationException;
import com.pluzenergia.visits.platform.shared.domain.exceptions.ResourceNotFoundException;
import com.pluzenergia.visits.platform.workforce.interfaces.acl.WorkforceContextFacade;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class AppointmentQueryServiceImpl implements AppointmentQueryService {

    private static final Comparator<Appointment> BY_DATE_AND_WINDOW = Comparator
            .comparing(Appointment::getVisitDate, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(a -> a.getWindow() == null ? null : a.getWindow().startTime(), Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(a -> a.getRouteOrder() == null ? Integer.MAX_VALUE : a.getRouteOrder())
            .thenComparing(a -> a.getCustomer().fullName());

    private final AppointmentRepository appointmentRepository;
    private final WorkforceContextFacade workforceContextFacade;
    private final Clock clock;
    private final int visitsPerTechnicianPerWindow;

    public AppointmentQueryServiceImpl(AppointmentRepository appointmentRepository, WorkforceContextFacade workforceContextFacade,
                                       Clock clock,
                                       @Value("${app.assistant.visits-per-technician-per-window:1}") int visitsPerTechnicianPerWindow) {
        this.appointmentRepository = appointmentRepository;
        this.workforceContextFacade = workforceContextFacade;
        this.clock = clock;
        this.visitsPerTechnicianPerWindow = visitsPerTechnicianPerWindow;
    }

    @Override
    public Optional<Appointment> handle(GetAppointmentByIdQuery query) {
        return appointmentRepository.findById(query.appointmentId());
    }

    @Override
    public List<Appointment> handle(SearchAppointmentsQuery q) {
        var base = (q.from() != null && q.to() != null)
                ? appointmentRepository.findByContractorIdAndVisitDateBetween(q.contractorId(), q.from(), q.to())
                : appointmentRepository.findByContractorId(q.contractorId());
        return base.stream()
                .filter(a -> q.statuses() == null || q.statuses().isEmpty() || q.statuses().contains(a.getStatus()))
                .filter(a -> q.zone() == null || a.getAddress().zone() == q.zone())
                .filter(a -> q.language() == null || a.getCustomer().language() == q.language())
                .filter(a -> q.technicianId() == null || q.technicianId().equals(a.getTechnicianId()))
                .filter(a -> q.assigned() == null || q.assigned() == a.isAssigned())
                .sorted(BY_DATE_AND_WINDOW)
                .toList();
    }

    @Override
    public List<Appointment> handle(GetTechnicianVisitsQuery q) {
        return appointmentRepository.findByTechnicianIdAndVisitDateBetween(q.technicianId(), q.from(), q.to()).stream()
                .filter(a -> a.getStatus() != AppointmentStatus.CANCELADO)
                .sorted(BY_DATE_AND_WINDOW)
                .toList();
    }

    @Override
    public List<SuggestedTechnician> handle(GetTechnicianSuggestionsQuery q) {
        var appointment = appointmentRepository.findById(q.appointmentId())
                .orElseThrow(() -> new ResourceNotFoundException("Cita no encontrada: " + q.appointmentId()));
        if (!appointment.getContractorId().equals(q.contractorId()))
            throw new ForbiddenOperationException("La cita no pertenece a tu contratista");
        var technicians = workforceContextFacade.fetchTechniciansByContractor(q.contractorId());
        Map<Long, Integer> load = appointment.getVisitDate() == null ? Map.of()
                : appointmentRepository.findByContractorIdAndVisitDateBetween(q.contractorId(), appointment.getVisitDate(), appointment.getVisitDate())
                .stream()
                .filter(a -> a.isAssigned() && a.getStatus() != AppointmentStatus.CANCELADO && !a.getId().equals(appointment.getId()))
                .collect(Collectors.groupingBy(Appointment::getTechnicianId, Collectors.summingInt(a -> 1)));
        return TechnicianSuggestionPolicy.rank(technicians, appointment.getCustomer().language(),
                appointment.getAddress().zone(), appointment.getLocation(), load);
    }

    /**
     * Capacity = technicians of the default contractor in the zone x visits per technician per window.
     * Booked = appointments of that zone and contractor, not cancelled, whose window overlaps the block.
     */
    @Override
    public List<AvailabilitySlot> handle(GetAvailabilityQuery q) {
        var contractorId = workforceContextFacade.fetchDefaultContractorId()
                .orElseThrow(() -> new BusinessRuleViolationException("No hay contratistas registrados"));
        var from = q.from() == null ? LocalDate.now(clock) : q.from();
        int days = q.days() == null ? AvailabilityCalculator.DEFAULT_DAYS : q.days();
        long technicians = workforceContextFacade.fetchTechniciansByContractor(contractorId).stream()
                .filter(t -> t.zone() == q.zone()).count();
        var appointments = appointmentRepository.findByContractorIdAndVisitDateBetween(contractorId, from, from.plusDays(days - 1))
                .stream().filter(a -> a.getAddress().zone() == q.zone()).toList();
        return AvailabilityCalculator.calculate(from, days, LocalDateTime.now(clock),
                (int) technicians * visitsPerTechnicianPerWindow, appointments);
    }

    /** Open appointments of a phone number, newest first. The phone is compared by its digits. */
    @Override
    public List<Appointment> handle(GetAssistantAppointmentsQuery q) {
        var digits = q.phone() == null ? "" : q.phone().replaceAll("\\D", "");
        if (digits.isEmpty()) throw new IllegalArgumentException("Indica un teléfono");
        return appointmentRepository.findByCustomerPhone(digits).stream()
                .filter(a -> !a.getStatus().isClosed())
                .sorted(Comparator.comparing(Appointment::getCreatedAt).reversed()
                        .thenComparing(Appointment::getId, Comparator.reverseOrder()))
                .toList();
    }
}
