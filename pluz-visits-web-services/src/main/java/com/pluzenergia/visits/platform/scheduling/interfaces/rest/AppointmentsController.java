package com.pluzenergia.visits.platform.scheduling.interfaces.rest;

import com.pluzenergia.visits.platform.scheduling.domain.model.aggregates.Appointment;
import com.pluzenergia.visits.platform.scheduling.domain.model.commands.*;
import com.pluzenergia.visits.platform.scheduling.domain.model.queries.GetAppointmentByIdQuery;
import com.pluzenergia.visits.platform.scheduling.domain.model.queries.GetTechnicianSuggestionsQuery;
import com.pluzenergia.visits.platform.scheduling.domain.model.queries.SearchAppointmentsQuery;
import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.AppointmentStatus;
import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.PhotoReviewStatus;
import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.PhotoType;
import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.TimeWindow;
import com.pluzenergia.visits.platform.scheduling.domain.services.AppointmentCommandService;
import com.pluzenergia.visits.platform.scheduling.domain.services.AppointmentQueryService;
import com.pluzenergia.visits.platform.scheduling.interfaces.rest.resources.*;
import com.pluzenergia.visits.platform.scheduling.interfaces.rest.transform.AppointmentResourceFromEntityAssembler;
import com.pluzenergia.visits.platform.scheduling.interfaces.rest.transform.ScheduleAppointmentCommandFromResourceAssembler;
import com.pluzenergia.visits.platform.scheduling.interfaces.rest.transform.TechnicianSuggestionResourceFromValueAssembler;
import com.pluzenergia.visits.platform.shared.domain.exceptions.ForbiddenOperationException;
import com.pluzenergia.visits.platform.shared.domain.exceptions.ResourceNotFoundException;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Language;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Zone;
import com.pluzenergia.visits.platform.workforce.interfaces.acl.ActorContext;
import com.pluzenergia.visits.platform.workforce.interfaces.acl.TechnicianSnapshot;
import com.pluzenergia.visits.platform.workforce.interfaces.acl.WorkforceContextFacade;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

/**
 * Appointments as seen by the contractor's coordinator and by the WhatsApp assistant integration.
 */
@RestController
@RequestMapping(value = "/api/v1/appointments", produces = APPLICATION_JSON_VALUE)
@Tag(name = "Appointments", description = "Citas de factibilidad: agendar (asistente), asignar técnico (contratista)")
public class AppointmentsController {

    private final AppointmentCommandService commandService;
    private final AppointmentQueryService queryService;
    private final WorkforceContextFacade workforceContextFacade;

    public AppointmentsController(AppointmentCommandService commandService, AppointmentQueryService queryService,
                                  WorkforceContextFacade workforceContextFacade) {
        this.commandService = commandService;
        this.queryService = queryService;
        this.workforceContextFacade = workforceContextFacade;
    }

    @Operation(summary = "Search the contractor's appointments")
    @GetMapping
    @PreAuthorize("hasRole('CONTRACTOR')")
    public ResponseEntity<List<AppointmentResource>> search(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) List<String> status,
            @RequestParam(required = false) String zone,
            @RequestParam(required = false) String language,
            @RequestParam(required = false) Long technicianId,
            @RequestParam(required = false) Boolean assigned) {
        var actor = workforceContextFacade.currentActor();
        Set<AppointmentStatus> statuses = status == null ? Set.of() : status.stream()
                .flatMap(s -> java.util.Arrays.stream(s.split(","))).map(String::trim).filter(s -> !s.isEmpty())
                .map(s -> AppointmentStatus.valueOf(s.toUpperCase())).collect(Collectors.toCollection(() -> EnumSet.noneOf(AppointmentStatus.class)));
        var query = new SearchAppointmentsQuery(actor.contractorId(), from, to == null ? from : to, statuses,
                blankToNull(zone) == null ? null : Zone.valueOf(zone.toUpperCase()),
                blankToNull(language) == null ? null : Language.valueOf(language.toUpperCase()),
                technicianId, assigned);
        var names = technicianNames(actor);
        return ResponseEntity.ok(queryService.handle(query).stream()
                .map(a -> AppointmentResourceFromEntityAssembler.toResourceFromEntity(a, names, false)).toList());
    }

    @Operation(summary = "Get an appointment")
    @GetMapping("/{appointmentId}")
    @PreAuthorize("hasAnyRole('CONTRACTOR','ASSISTANT')")
    public ResponseEntity<AppointmentResource> getById(@PathVariable Long appointmentId) {
        var actor = workforceContextFacade.currentActor();
        var appointment = queryService.handle(new GetAppointmentByIdQuery(appointmentId))
                .orElseThrow(() -> new ResourceNotFoundException("Cita no encontrada: " + appointmentId));
        requireVisibleTo(actor, appointment);
        return ResponseEntity.ok(toResource(actor, appointment));
    }

    @Operation(summary = "Schedule an appointment (WhatsApp assistant, round 1)")
    @PostMapping(consumes = APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAnyRole('ASSISTANT','CONTRACTOR')")
    public ResponseEntity<AppointmentResource> schedule(@Valid @RequestBody ScheduleAppointmentResource resource) {
        var actor = workforceContextFacade.currentActor();
        var command = ScheduleAppointmentCommandFromResourceAssembler.toCommandFromResource(resource);
        if (actor.isContractor()) command = new ScheduleAppointmentCommand(actor.contractorId(), command.customer(),
                command.address(), command.location(), command.visitDate(), command.window());
        var appointment = commandService.handle(command);
        return ResponseEntity.created(URI.create("/api/v1/appointments/" + appointment.getId()))
                .body(toResource(actor, appointment));
    }

    @Operation(summary = "Customer picks a slot after being pending or not contacted (assistant)")
    @PatchMapping(value = "/{appointmentId}/schedule-confirmation", consumes = APPLICATION_JSON_VALUE)
    @PreAuthorize("hasRole('ASSISTANT')")
    public ResponseEntity<AppointmentResource> confirmSchedule(@PathVariable Long appointmentId,
                                                               @Valid @RequestBody ScheduleSlotResource resource) {
        var appointment = commandService.handle(new ConfirmAppointmentScheduleCommand(appointmentId, resource.visitDate(),
                new TimeWindow(resource.windowStart(), resource.windowEnd())));
        return ResponseEntity.ok(toResource(workforceContextFacade.currentActor(), appointment));
    }

    @Operation(summary = "Mark as not contacted after 3 days of reminders (assistant, round 2)")
    @PatchMapping(value = "/{appointmentId}/no-contact", consumes = APPLICATION_JSON_VALUE)
    @PreAuthorize("hasRole('ASSISTANT')")
    public ResponseEntity<AppointmentResource> markNotContacted(@PathVariable Long appointmentId,
                                                                @RequestBody NotContactedResource resource) {
        var appointment = commandService.handle(new MarkAppointmentNotContactedCommand(appointmentId, resource.offeredDates()));
        return ResponseEntity.ok(toResource(workforceContextFacade.currentActor(), appointment));
    }

    @Operation(summary = "Reschedule (allowed while Pendiente, Confirmado or Reprogramado)")
    @PatchMapping(value = "/{appointmentId}/reschedule", consumes = APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAnyRole('ASSISTANT','CONTRACTOR')")
    public ResponseEntity<AppointmentResource> reschedule(@PathVariable Long appointmentId,
                                                          @Valid @RequestBody ScheduleSlotResource resource) {
        var actor = workforceContextFacade.currentActor();
        requireVisibleTo(actor, appointmentId);
        var appointment = commandService.handle(new RescheduleAppointmentCommand(appointmentId, resource.visitDate(),
                new TimeWindow(resource.windowStart(), resource.windowEnd())));
        return ResponseEntity.ok(toResource(actor, appointment));
    }

    @Operation(summary = "Cancel an appointment")
    @PatchMapping("/{appointmentId}/cancellation")
    @PreAuthorize("hasAnyRole('ASSISTANT','CONTRACTOR')")
    public ResponseEntity<AppointmentResource> cancel(@PathVariable Long appointmentId) {
        var actor = workforceContextFacade.currentActor();
        requireVisibleTo(actor, appointmentId);
        return ResponseEntity.ok(toResource(actor, commandService.handle(new CancelAppointmentCommand(appointmentId))));
    }

    @Operation(summary = "Register a photo reviewed by the AI (assistant)")
    @PostMapping(value = "/{appointmentId}/photos", consumes = APPLICATION_JSON_VALUE)
    @PreAuthorize("hasRole('ASSISTANT')")
    public ResponseEntity<AppointmentResource> registerPhoto(@PathVariable Long appointmentId,
                                                             @Valid @RequestBody RegisterPhotoResource resource) {
        var appointment = commandService.handle(new RegisterPhotoEvidenceCommand(appointmentId,
                PhotoType.valueOf(resource.type().toUpperCase()), PhotoReviewStatus.valueOf(resource.reviewStatus().toUpperCase()),
                resource.url(), resource.note()));
        return ResponseEntity.ok(toResource(workforceContextFacade.currentActor(), appointment));
    }

    @Operation(summary = "Technicians ranked for the appointment: language, then distance to the customer, then zone and load (full ones last)")
    @GetMapping("/{appointmentId}/technician-suggestions")
    @PreAuthorize("hasRole('CONTRACTOR')")
    public ResponseEntity<List<TechnicianSuggestionResource>> suggestions(@PathVariable Long appointmentId) {
        var actor = workforceContextFacade.currentActor();
        return ResponseEntity.ok(queryService.handle(new GetTechnicianSuggestionsQuery(appointmentId, actor.contractorId()))
                .stream().map(TechnicianSuggestionResourceFromValueAssembler::toResource).toList());
    }

    @Operation(summary = "Assign a technician. The customer receives date, window and technician name by WhatsApp")
    @PatchMapping(value = "/{appointmentId}/technician", consumes = APPLICATION_JSON_VALUE)
    @PreAuthorize("hasRole('CONTRACTOR')")
    public ResponseEntity<AppointmentResource> assign(@PathVariable Long appointmentId,
                                                      @Valid @RequestBody AssignTechnicianResource resource) {
        var actor = workforceContextFacade.currentActor();
        var appointment = commandService.handle(new AssignTechnicianCommand(appointmentId, resource.technicianId(), actor.contractorId()));
        return ResponseEntity.ok(toResource(actor, appointment));
    }

    @Operation(summary = "Corrects the reference and/or the location while the appointment is not closed (assistant, 'no es ahí')")
    @PatchMapping(value = "/{appointmentId}/address", consumes = APPLICATION_JSON_VALUE)
    @PreAuthorize("hasRole('ASSISTANT')")
    public ResponseEntity<AppointmentResource> updateAddress(@PathVariable Long appointmentId,
                                                             @RequestBody UpdateAddressResource resource) {
        var appointment = commandService.handle(new UpdateAppointmentAddressCommand(appointmentId, resource.reference(),
                resource.latitude(), resource.longitude()));
        return ResponseEntity.ok(toResource(workforceContextFacade.currentActor(), appointment));
    }

    private AppointmentResource toResource(ActorContext actor, Appointment appointment) {
        Function<Long, String> names = actor.contractorId() != null ? technicianNames(actor)
                : id -> workforceContextFacade.fetchTechnician(id).map(TechnicianSnapshot::fullName).orElse(null);
        return AppointmentResourceFromEntityAssembler.toResourceFromEntity(appointment, names, actor.isAssistant());
    }

    private Function<Long, String> technicianNames(ActorContext actor) {
        Map<Long, String> names = workforceContextFacade.fetchTechniciansByContractor(actor.contractorId()).stream()
                .collect(Collectors.toMap(TechnicianSnapshot::id, TechnicianSnapshot::fullName));
        return names::get;
    }

    private void requireVisibleTo(ActorContext actor, Long appointmentId) {
        var appointment = queryService.handle(new GetAppointmentByIdQuery(appointmentId))
                .orElseThrow(() -> new ResourceNotFoundException("Cita no encontrada: " + appointmentId));
        requireVisibleTo(actor, appointment);
    }

    private static void requireVisibleTo(ActorContext actor, Appointment appointment) {
        if (actor.isContractor() && !appointment.getContractorId().equals(actor.contractorId()))
            throw new ForbiddenOperationException("La cita no pertenece a tu contratista");
    }

    private static String blankToNull(String value) { return value == null || value.isBlank() ? null : value; }
}
