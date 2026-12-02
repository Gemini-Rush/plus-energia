package com.pluzenergia.visits.platform.scheduling.application.acl;

import com.pluzenergia.visits.platform.scheduling.domain.model.aggregates.Appointment;
import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.AppointmentStatus;
import com.pluzenergia.visits.platform.scheduling.infrastructure.persistence.jpa.repositories.AppointmentRepository;
import com.pluzenergia.visits.platform.scheduling.interfaces.acl.AppointmentSnapshot;
import com.pluzenergia.visits.platform.scheduling.interfaces.acl.RoutePosition;
import com.pluzenergia.visits.platform.scheduling.interfaces.acl.SchedulingContextFacade;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Service
public class SchedulingContextFacadeImpl implements SchedulingContextFacade {

    private final AppointmentRepository appointmentRepository;
    private final Clock clock;

    public SchedulingContextFacadeImpl(AppointmentRepository appointmentRepository, Clock clock) {
        this.appointmentRepository = appointmentRepository;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AppointmentSnapshot> fetchAppointment(Long appointmentId) {
        return appointmentRepository.findById(appointmentId).map(SchedulingContextFacadeImpl::toSnapshot);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppointmentSnapshot> fetchTechnicianAppointments(Long technicianId, LocalDate date) {
        return appointmentRepository.findByTechnicianIdAndVisitDate(technicianId, date).stream()
                .filter(a -> a.getStatus() != AppointmentStatus.CANCELADO)
                .map(SchedulingContextFacadeImpl::toSnapshot).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppointmentSnapshot> fetchContractorAppointments(Long contractorId, LocalDate from, LocalDate to) {
        return appointmentRepository.findByContractorIdAndVisitDateBetween(contractorId, from, to).stream()
                .map(SchedulingContextFacadeImpl::toSnapshot).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppointmentSnapshot> fetchAllContractorAppointments(Long contractorId) {
        return appointmentRepository.findByContractorId(contractorId).stream()
                .map(SchedulingContextFacadeImpl::toSnapshot).toList();
    }

    @Override
    @Transactional
    public void updateRoutePositions(List<RoutePosition> positions) {
        positions.forEach(p -> appointmentRepository.findById(p.appointmentId()).ifPresent(a -> {
            a.updateRoutePosition(p.order(), p.estimatedArrival());
            appointmentRepository.save(a);
        }));
    }

    @Override
    @Transactional
    public void notifyTechnicianOnTheWay(Long appointmentId, int etaMinutes) {
        appointmentRepository.findById(appointmentId).ifPresent(a -> {
            a.markOnTheWay(etaMinutes, clock.instant());
            appointmentRepository.save(a);
        });
    }

    @Override
    @Transactional
    public void delayArrival(Long appointmentId, int minutes) {
        appointmentRepository.findById(appointmentId).ifPresent(a -> {
            a.delayArrival(minutes);
            appointmentRepository.save(a);
        });
    }

    public static AppointmentSnapshot toSnapshot(Appointment a) {
        var c = a.getCustomer();
        var ad = a.getAddress();
        return new AppointmentSnapshot(a.getId(), a.getRequestNumber(), a.getContractorId(), a.getTechnicianId(),
                c.fullName(), c.attendeeName(), c.firstName(), c.phone(), c.language(),
                ad.street(), ad.reference(), ad.district(), ad.zone(), a.getLocation(),
                a.getVisitDate(), a.getWindow() == null ? null : a.getWindow().startTime(),
                a.getWindow() == null ? null : a.getWindow().endTime(),
                a.getStatus().name(), a.getStatus().label(), a.getVisitCode(),
                a.getRouteOrder(), a.getEstimatedArrival(), a.getOnTheWayAt(), a.getStartedAt(), a.getClosedAt(),
                a.getRescheduleCount(), a.photosSummary());
    }
}
