package com.pluzenergia.visits.platform.scheduling.application.internal.queryservices;

import com.pluzenergia.visits.platform.scheduling.domain.model.aggregates.Appointment;
import com.pluzenergia.visits.platform.scheduling.domain.model.queries.*;
import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.AppointmentStatus;
import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.SuggestedTechnician;
import com.pluzenergia.visits.platform.scheduling.domain.services.AppointmentQueryService;
import com.pluzenergia.visits.platform.scheduling.domain.services.TechnicianSuggestionPolicy;
import com.pluzenergia.visits.platform.scheduling.infrastructure.persistence.jpa.repositories.AppointmentRepository;
import com.pluzenergia.visits.platform.shared.domain.exceptions.ForbiddenOperationException;
import com.pluzenergia.visits.platform.shared.domain.exceptions.ResourceNotFoundException;
import com.pluzenergia.visits.platform.workforce.interfaces.acl.WorkforceContextFacade;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

    public AppointmentQueryServiceImpl(AppointmentRepository appointmentRepository, WorkforceContextFacade workforceContextFacade) {
        this.appointmentRepository = appointmentRepository;
        this.workforceContextFacade = workforceContextFacade;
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
                appointment.getAddress().zone(), load);
    }
}
