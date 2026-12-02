package com.pluzenergia.visits.platform.routing.application.internal.eventhandlers;

import com.pluzenergia.visits.platform.routing.domain.model.commands.AdvanceRouteAfterVisitClosedCommand;
import com.pluzenergia.visits.platform.routing.domain.model.commands.RecomputeRouteCommand;
import com.pluzenergia.visits.platform.routing.domain.model.commands.RecordRouteChangeCommand;
import com.pluzenergia.visits.platform.routing.domain.model.valueobjects.RouteChangeKind;
import com.pluzenergia.visits.platform.routing.domain.services.RouteCommandService;
import com.pluzenergia.visits.platform.scheduling.domain.model.events.AppointmentCancelledEvent;
import com.pluzenergia.visits.platform.scheduling.domain.model.events.AppointmentRescheduledEvent;
import com.pluzenergia.visits.platform.scheduling.domain.model.events.TechnicianAssignedEvent;
import com.pluzenergia.visits.platform.scheduling.domain.model.events.VisitClosedEvent;
import com.pluzenergia.visits.platform.scheduling.interfaces.acl.SchedulingContextFacade;
import com.pluzenergia.visits.platform.workforce.interfaces.acl.TechnicianSnapshot;
import com.pluzenergia.visits.platform.workforce.interfaces.acl.WorkforceContextFacade;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;

/**
 * Keeps routes in order when appointments change. Runs after the scheduling transaction commits,
 * in its own transaction.
 */
@Component
public class SchedulingEventsRouteHandler {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.forLanguageTag("es-PE"));

    private final RouteCommandService routeCommandService;
    private final SchedulingContextFacade schedulingContextFacade;
    private final WorkforceContextFacade workforceContextFacade;

    public SchedulingEventsRouteHandler(RouteCommandService routeCommandService, SchedulingContextFacade schedulingContextFacade,
                                        WorkforceContextFacade workforceContextFacade) {
        this.routeCommandService = routeCommandService;
        this.schedulingContextFacade = schedulingContextFacade;
        this.workforceContextFacade = workforceContextFacade;
    }

    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void on(TechnicianAssignedEvent event) {
        routeCommandService.handle(new RecomputeRouteCommand(event.technicianId(), event.visitDate()));
        if (event.previousTechnicianId() != null && !Objects.equals(event.previousTechnicianId(), event.technicianId())) {
            routeCommandService.handle(new RecomputeRouteCommand(event.previousTechnicianId(), event.visitDate()));
            schedulingContextFacade.fetchAppointment(event.appointmentId()).ifPresent(a ->
                    routeCommandService.handle(new RecordRouteChangeCommand(a.contractorId(), event.previousTechnicianId(),
                            event.visitDate(), RouteChangeKind.REASSIGNED,
                            a.customerName() + " pasó a " + name(event.technicianId()) + ". La ruta de "
                                    + name(event.previousTechnicianId()) + " se reordenó sola.")));
        }
    }

    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void on(AppointmentRescheduledEvent event) {
        if (event.technicianId() == null) return;
        routeCommandService.handle(new RecomputeRouteCommand(event.technicianId(), event.newDate()));
        if (event.previousDate() != null) {
            routeCommandService.handle(new RecomputeRouteCommand(event.technicianId(), event.previousDate()));
            schedulingContextFacade.fetchAppointment(event.appointmentId()).ifPresent(a ->
                    routeCommandService.handle(new RecordRouteChangeCommand(a.contractorId(), event.technicianId(),
                            event.previousDate(), RouteChangeKind.RESCHEDULED,
                            a.customerName() + " reprogramó su cita para el " + DAY.format(event.newDate())
                                    + ". La ruta de " + name(event.technicianId()) + " se reordenó sola.")));
        }
    }

    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void on(AppointmentCancelledEvent event) {
        if (event.technicianId() == null || event.visitDate() == null) return;
        routeCommandService.handle(new RecomputeRouteCommand(event.technicianId(), event.visitDate()));
        schedulingContextFacade.fetchAppointment(event.appointmentId()).ifPresent(a ->
                routeCommandService.handle(new RecordRouteChangeCommand(a.contractorId(), event.technicianId(),
                        event.visitDate(), RouteChangeKind.CANCELLED,
                        a.customerName() + " canceló su cita. La ruta de " + name(event.technicianId()) + " se reordenó sola.")));
    }

    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void on(VisitClosedEvent event) {
        routeCommandService.handle(new AdvanceRouteAfterVisitClosedCommand(event.technicianId(), event.visitDate()));
    }

    private String name(Long technicianId) {
        return workforceContextFacade.fetchTechnician(technicianId).map(TechnicianSnapshot::fullName).orElse("el técnico");
    }

}
