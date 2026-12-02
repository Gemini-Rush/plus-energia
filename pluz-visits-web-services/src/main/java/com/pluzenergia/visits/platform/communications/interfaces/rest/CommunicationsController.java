package com.pluzenergia.visits.platform.communications.interfaces.rest;

import com.pluzenergia.visits.platform.communications.application.internal.commandservices.CommunicationCommandServiceImpl;
import com.pluzenergia.visits.platform.communications.domain.model.commands.RegisterCustomerReplyCommand;
import com.pluzenergia.visits.platform.communications.domain.model.commands.SendTechnicianMessageCommand;
import com.pluzenergia.visits.platform.communications.domain.model.queries.GetConversationQuery;
import com.pluzenergia.visits.platform.communications.domain.model.queries.GetCustomerNotificationsQuery;
import com.pluzenergia.visits.platform.communications.domain.services.CommunicationCommandService;
import com.pluzenergia.visits.platform.communications.domain.services.CommunicationQueryService;
import com.pluzenergia.visits.platform.communications.interfaces.rest.resources.*;
import com.pluzenergia.visits.platform.communications.interfaces.rest.transform.CommunicationResourceAssembler;
import com.pluzenergia.visits.platform.scheduling.interfaces.acl.AppointmentSnapshot;
import com.pluzenergia.visits.platform.scheduling.interfaces.acl.SchedulingContextFacade;
import com.pluzenergia.visits.platform.shared.domain.exceptions.ForbiddenOperationException;
import com.pluzenergia.visits.platform.shared.domain.exceptions.ResourceNotFoundException;
import com.pluzenergia.visits.platform.workforce.interfaces.acl.WorkforceContextFacade;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@RestController
@RequestMapping(value = "/api/v1", produces = APPLICATION_JSON_VALUE)
@Tag(name = "Communications", description = "Chat técnico-cliente y mensajes de WhatsApp enviados al cliente")
public class CommunicationsController {

    private static final List<String> QUICK_REPLIES = List.of("Ya llegué", "Estoy en la puerta",
            CommunicationCommandServiceImpl.QUICK_CANNOT_FIND, CommunicationCommandServiceImpl.QUICK_DELAYED);

    private final CommunicationCommandService commandService;
    private final CommunicationQueryService queryService;
    private final SchedulingContextFacade schedulingContextFacade;
    private final WorkforceContextFacade workforceContextFacade;
    private final Clock clock;

    public CommunicationsController(CommunicationCommandService commandService, CommunicationQueryService queryService,
                                    SchedulingContextFacade schedulingContextFacade,
                                    WorkforceContextFacade workforceContextFacade, Clock clock) {
        this.commandService = commandService;
        this.queryService = queryService;
        this.schedulingContextFacade = schedulingContextFacade;
        this.workforceContextFacade = workforceContextFacade;
        this.clock = clock;
    }

    @Operation(summary = "Chat with the customer of one of my visits")
    @GetMapping("/technicians/me/visits/{appointmentId}/messages")
    @PreAuthorize("hasRole('TECHNICIAN')")
    public ResponseEntity<ConversationResource> conversation(@PathVariable Long appointmentId) {
        var appointment = ownVisit(appointmentId);
        var messages = queryService.handle(new GetConversationQuery(appointmentId)).stream()
                .map(CommunicationResourceAssembler::toResource).toList();
        return ResponseEntity.ok(new ConversationResource(appointmentId, appointment.isChatOpen(), QUICK_REPLIES, messages));
    }

    @Operation(summary = "Send a message to the customer (it reaches him through the official Pluz WhatsApp)")
    @PostMapping(value = "/technicians/me/visits/{appointmentId}/messages", consumes = APPLICATION_JSON_VALUE)
    @PreAuthorize("hasRole('TECHNICIAN')")
    public ResponseEntity<List<ConversationMessageResource>> send(@PathVariable Long appointmentId,
                                                                  @Valid @RequestBody SendMessageResource resource) {
        var technicianId = workforceContextFacade.currentActor().technicianId();
        var created = commandService.handle(new SendTechnicianMessageCommand(appointmentId, technicianId, resource.text()));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(created.stream().map(CommunicationResourceAssembler::toResource).toList());
    }

    @Operation(summary = "Customer reply received by WhatsApp (assistant integration)")
    @PostMapping(value = "/assistant/visits/{appointmentId}/customer-messages", consumes = APPLICATION_JSON_VALUE)
    @PreAuthorize("hasRole('ASSISTANT')")
    public ResponseEntity<ConversationMessageResource> customerReply(@PathVariable Long appointmentId,
                                                                     @Valid @RequestBody SendMessageResource resource) {
        var message = commandService.handle(new RegisterCustomerReplyCommand(appointmentId, resource.text()));
        return ResponseEntity.status(HttpStatus.CREATED).body(CommunicationResourceAssembler.toResource(message));
    }

    @Operation(summary = "WhatsApp messages sent to the customer of an appointment")
    @GetMapping("/appointments/{appointmentId}/notifications")
    @PreAuthorize("hasAnyRole('CONTRACTOR','ASSISTANT')")
    public ResponseEntity<List<CustomerNotificationResource>> appointmentNotifications(@PathVariable Long appointmentId) {
        var actor = workforceContextFacade.currentActor();
        var appointment = schedulingContextFacade.fetchAppointment(appointmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Cita no encontrada: " + appointmentId));
        if (actor.isContractor() && !appointment.contractorId().equals(actor.contractorId()))
            throw new ForbiddenOperationException("La cita no pertenece a tu contratista");
        return ResponseEntity.ok(queryService.handle(new GetCustomerNotificationsQuery(appointmentId, null, null)).stream()
                .map(CommunicationResourceAssembler::toResource).toList());
    }

    @Operation(summary = "WhatsApp messages sent to customers of my contractor on a day (default today)")
    @GetMapping("/notifications")
    @PreAuthorize("hasRole('CONTRACTOR')")
    public ResponseEntity<List<CustomerNotificationResource>> notifications(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        var actor = workforceContextFacade.currentActor();
        var day = date != null ? date : LocalDate.now(clock);
        return ResponseEntity.ok(queryService.handle(new GetCustomerNotificationsQuery(null, actor.contractorId(), day)).stream()
                .map(CommunicationResourceAssembler::toResource).toList());
    }

    private AppointmentSnapshot ownVisit(Long appointmentId) {
        var technicianId = workforceContextFacade.currentActor().technicianId();
        var appointment = schedulingContextFacade.fetchAppointment(appointmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Visita no encontrada: " + appointmentId));
        if (!technicianId.equals(appointment.technicianId()))
            throw new ForbiddenOperationException("Esta visita no está asignada a ti");
        return appointment;
    }
}
