package com.pluzenergia.visits.platform.scheduling.application.internal.commandservices;

import com.pluzenergia.visits.platform.scheduling.domain.model.aggregates.Appointment;
import com.pluzenergia.visits.platform.scheduling.domain.model.commands.*;
import com.pluzenergia.visits.platform.scheduling.domain.model.entities.PhotoEvidence;
import com.pluzenergia.visits.platform.scheduling.domain.services.AppointmentCommandService;
import com.pluzenergia.visits.platform.scheduling.infrastructure.persistence.jpa.repositories.AppointmentRepository;
import com.pluzenergia.visits.platform.shared.domain.exceptions.BusinessRuleViolationException;
import com.pluzenergia.visits.platform.shared.domain.exceptions.ForbiddenOperationException;
import com.pluzenergia.visits.platform.shared.domain.exceptions.ResourceNotFoundException;
import com.pluzenergia.visits.platform.workforce.interfaces.acl.WorkforceContextFacade;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

@Service
@Transactional
public class AppointmentCommandServiceImpl implements AppointmentCommandService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final AppointmentRepository appointmentRepository;
    private final WorkforceContextFacade workforceContextFacade;
    private final Clock clock;

    public AppointmentCommandServiceImpl(AppointmentRepository appointmentRepository,
                                         WorkforceContextFacade workforceContextFacade, Clock clock) {
        this.appointmentRepository = appointmentRepository;
        this.workforceContextFacade = workforceContextFacade;
        this.clock = clock;
    }

    @Override
    public Appointment handle(ScheduleAppointmentCommand command) {
        var contractorId = command.contractorId() != null ? command.contractorId()
                : workforceContextFacade.fetchDefaultContractorId()
                .orElseThrow(() -> new BusinessRuleViolationException("No hay contratistas registrados"));
        if (command.visitDate() != null && command.visitDate().isBefore(LocalDate.now(clock)))
            throw new BusinessRuleViolationException("La fecha de la visita no puede estar en el pasado");
        var appointment = Appointment.schedule(nextRequestNumber(), contractorId, command.customer(), command.address(),
                command.location(), command.visitDate(), command.window());
        return appointmentRepository.save(appointment);
    }

    @Override
    public Appointment handle(ConfirmAppointmentScheduleCommand command) {
        var appointment = find(command.appointmentId());
        appointment.confirmSchedule(command.visitDate(), command.window());
        return appointmentRepository.save(appointment);
    }

    @Override
    public Appointment handle(MarkAppointmentNotContactedCommand command) {
        var appointment = find(command.appointmentId());
        appointment.markNotContacted(command.offeredDates());
        return appointmentRepository.save(appointment);
    }

    @Override
    public Appointment handle(AssignTechnicianCommand command) {
        var appointment = find(command.appointmentId());
        if (!appointment.getContractorId().equals(command.contractorId()))
            throw new ForbiddenOperationException("La cita no pertenece a tu contratista");
        var technician = workforceContextFacade.fetchTechnician(command.technicianId())
                .orElseThrow(() -> new ResourceNotFoundException("Técnico no encontrado: " + command.technicianId()));
        if (!technician.contractorId().equals(command.contractorId()))
            throw new ForbiddenOperationException("El técnico no pertenece a tu contratista");
        appointment.assignTechnician(technician.id(), clock.instant());
        return appointmentRepository.save(appointment);
    }

    @Override
    public Appointment handle(RescheduleAppointmentCommand command) {
        if (command.visitDate() != null && command.visitDate().isBefore(LocalDate.now(clock)))
            throw new BusinessRuleViolationException("La nueva fecha no puede estar en el pasado");
        var appointment = find(command.appointmentId());
        appointment.reschedule(command.visitDate(), command.window());
        return appointmentRepository.save(appointment);
    }

    @Override
    public Appointment handle(CancelAppointmentCommand command) {
        var appointment = find(command.appointmentId());
        appointment.cancel();
        return appointmentRepository.save(appointment);
    }

    @Override
    public Appointment handle(RegisterPhotoEvidenceCommand command) {
        var appointment = find(command.appointmentId());
        appointment.registerPhoto(new PhotoEvidence(command.type(), command.reviewStatus(), command.url(), command.note(),
                clock.instant()));
        return appointmentRepository.save(appointment);
    }

    @Override
    public Appointment handle(ConfirmVisitCodeCommand command) {
        var appointment = find(command.appointmentId());
        appointment.confirmVisitCode(command.technicianId(), command.code(), LocalDate.now(clock), clock.instant());
        return appointmentRepository.save(appointment);
    }

    @Override
    public Appointment handle(CompleteVisitCommand command) {
        var appointment = find(command.appointmentId());
        appointment.complete(command.technicianId(), clock.instant());
        return appointmentRepository.save(appointment);
    }

    @Override
    public Appointment handle(MarkCustomerAbsentCommand command) {
        var appointment = find(command.appointmentId());
        appointment.markCustomerAbsent(command.technicianId(), LocalDate.now(clock), clock.instant());
        return appointmentRepository.save(appointment);
    }

    @Override
    public Appointment handle(UpdateAppointmentAddressCommand command) {
        var appointment = find(command.appointmentId());
        appointment.updateAddressDetails(command.reference(), command.latitude(), command.longitude());
        return appointmentRepository.save(appointment);
    }

    private Appointment find(Long id) {
        return appointmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cita no encontrada: " + id));
    }

    private String nextRequestNumber() {
        var prefix = "FAC-" + LocalDate.now(clock).format(DateTimeFormatter.ofPattern("yyMMdd")) + "-";
        String candidate;
        do {
            candidate = prefix + String.format("%04d", RANDOM.nextInt(10000));
        } while (appointmentRepository.existsByRequestNumber(candidate));
        return candidate;
    }
}
