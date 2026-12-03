package com.pluzenergia.visits.platform.communications.application.internal.eventhandlers;

import com.pluzenergia.visits.platform.communications.domain.model.commands.NotifyCustomerCommand;
import com.pluzenergia.visits.platform.communications.domain.model.valueobjects.NotificationKind;
import com.pluzenergia.visits.platform.communications.domain.services.CommunicationCommandService;
import com.pluzenergia.visits.platform.communications.domain.services.MessageTemplates;
import com.pluzenergia.visits.platform.scheduling.domain.model.events.*;
import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.VisitOutcome;
import com.pluzenergia.visits.platform.scheduling.interfaces.acl.AppointmentSnapshot;
import com.pluzenergia.visits.platform.scheduling.interfaces.acl.SchedulingContextFacade;
import com.pluzenergia.visits.platform.workforce.interfaces.acl.TechnicianSnapshot;
import com.pluzenergia.visits.platform.workforce.interfaces.acl.WorkforceContextFacade;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.Comparator;
import java.util.LinkedHashMap;

/** Sends the WhatsApp messages the customer receives along the visit lifecycle. */
@Component
public class SchedulingEventsNotificationHandler {

    private final CommunicationCommandService commandService;
    private final SchedulingContextFacade schedulingContextFacade;
    private final WorkforceContextFacade workforceContextFacade;

    public SchedulingEventsNotificationHandler(CommunicationCommandService commandService,
                                               SchedulingContextFacade schedulingContextFacade,
                                               WorkforceContextFacade workforceContextFacade) {
        this.commandService = commandService;
        this.schedulingContextFacade = schedulingContextFacade;
        this.workforceContextFacade = workforceContextFacade;
    }

    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void on(TechnicianAssignedEvent event) {
        var a = appointment(event.appointmentId());
        var technician = workforceContextFacade.fetchTechnician(event.technicianId()).orElseThrow();
        var languages = technician.languages().stream().sorted(Comparator.comparingInt(Enum::ordinal)).map(l -> l.label()).toList();
        notify(a, NotificationKind.TECHNICIAN_ASSIGNED, MessageTemplates.technicianAssigned(
                MessageTemplates.longDate(a.visitDate()), MessageTemplates.window(a.windowStart(), a.windowEnd()),
                technician.fullName(), MessageTemplates.languages(languages)));
    }

    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void on(AppointmentRescheduledEvent event) {
        var a = appointment(event.appointmentId());
        notify(a, NotificationKind.RESCHEDULED, MessageTemplates.rescheduled(a.attendeeFirstName(),
                MessageTemplates.longDate(a.visitDate()), MessageTemplates.window(a.windowStart(), a.windowEnd())));
    }

    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void on(AppointmentCancelledEvent event) {
        var a = appointment(event.appointmentId());
        notify(a, NotificationKind.CANCELLED, MessageTemplates.cancelled(a.attendeeFirstName()));
    }

    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void on(TechnicianOnTheWayEvent event) {
        var a = appointment(event.appointmentId());
        var name = workforceContextFacade.fetchTechnician(event.technicianId()).map(TechnicianSnapshot::fullName).orElse("Tu técnico");
        var data = new LinkedHashMap<String, Object>();
        data.put("visitCode", a.visitCode());
        data.put("etaMinutes", event.etaMinutes());
        data.put("technicianName", name);
        commandService.handle(new NotifyCustomerCommand(a.id(), NotificationKind.ON_THE_WAY,
                MessageTemplates.onTheWay(name, event.etaMinutes(), a.visitCode()), data));
    }

    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void on(VisitStartedEvent event) {
        notify(appointment(event.appointmentId()), NotificationKind.VISIT_STARTED, MessageTemplates.visitStarted());
    }

    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void on(VisitClosedEvent event) {
        var a = appointment(event.appointmentId());
        if (event.outcome() == VisitOutcome.ATTENDED)
            notify(a, NotificationKind.VISIT_ATTENDED, MessageTemplates.attended(a.attendeeFirstName()));
        else
            notify(a, NotificationKind.CUSTOMER_ABSENT, MessageTemplates.absent());
    }

    private AppointmentSnapshot appointment(Long id) {
        return schedulingContextFacade.fetchAppointment(id).orElseThrow();
    }

    private void notify(AppointmentSnapshot a, NotificationKind kind, String body) {
        commandService.handle(new NotifyCustomerCommand(a.id(), kind, body));
    }
}
