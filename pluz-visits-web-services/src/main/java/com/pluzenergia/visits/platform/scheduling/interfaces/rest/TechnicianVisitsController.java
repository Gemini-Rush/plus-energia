package com.pluzenergia.visits.platform.scheduling.interfaces.rest;

import com.pluzenergia.visits.platform.scheduling.domain.model.aggregates.Appointment;
import com.pluzenergia.visits.platform.scheduling.domain.model.commands.CompleteVisitCommand;
import com.pluzenergia.visits.platform.scheduling.domain.model.commands.ConfirmVisitCodeCommand;
import com.pluzenergia.visits.platform.scheduling.domain.model.commands.MarkCustomerAbsentCommand;
import com.pluzenergia.visits.platform.scheduling.domain.model.queries.GetAppointmentByIdQuery;
import com.pluzenergia.visits.platform.scheduling.domain.model.queries.GetTechnicianVisitsQuery;
import com.pluzenergia.visits.platform.scheduling.domain.services.AppointmentCommandService;
import com.pluzenergia.visits.platform.scheduling.domain.services.AppointmentQueryService;
import com.pluzenergia.visits.platform.scheduling.interfaces.rest.resources.AppointmentResource;
import com.pluzenergia.visits.platform.scheduling.interfaces.rest.resources.ConfirmVisitCodeResource;
import com.pluzenergia.visits.platform.scheduling.interfaces.rest.transform.AppointmentResourceFromEntityAssembler;
import com.pluzenergia.visits.platform.shared.domain.exceptions.ForbiddenOperationException;
import com.pluzenergia.visits.platform.shared.domain.exceptions.ResourceNotFoundException;
import com.pluzenergia.visits.platform.workforce.interfaces.acl.TechnicianSnapshot;
import com.pluzenergia.visits.platform.workforce.interfaces.acl.WorkforceContextFacade;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

/** Visits of the signed in technician and the actions he performs on site. */
@RestController
@RequestMapping(value = "/api/v1/technicians/me/visits", produces = APPLICATION_JSON_VALUE)
@PreAuthorize("hasRole('TECHNICIAN')")
@Tag(name = "Technician visits", description = "Visitas del técnico: código de visita, atendido, cliente ausente")
public class TechnicianVisitsController {

    private final AppointmentCommandService commandService;
    private final AppointmentQueryService queryService;
    private final WorkforceContextFacade workforceContextFacade;
    private final Clock clock;

    public TechnicianVisitsController(AppointmentCommandService commandService, AppointmentQueryService queryService,
                                      WorkforceContextFacade workforceContextFacade, Clock clock) {
        this.commandService = commandService;
        this.queryService = queryService;
        this.workforceContextFacade = workforceContextFacade;
        this.clock = clock;
    }

    @Operation(summary = "My visits between two dates (default: this week, Monday to Sunday)")
    @GetMapping
    public ResponseEntity<List<AppointmentResource>> myVisits(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        var technicianId = workforceContextFacade.currentActor().technicianId();
        var today = LocalDate.now(clock);
        var start = from != null ? from : today.minusDays(today.getDayOfWeek().getValue() - 1L);
        var end = to != null ? to : start.plusDays(6);
        var visits = queryService.handle(new GetTechnicianVisitsQuery(technicianId, start, end));
        return ResponseEntity.ok(visits.stream().map(this::toResource).toList());
    }

    @Operation(summary = "One of my visits")
    @GetMapping("/{appointmentId}")
    public ResponseEntity<AppointmentResource> myVisit(@PathVariable Long appointmentId) {
        return ResponseEntity.ok(toResource(findOwn(appointmentId)));
    }

    @Operation(summary = "Confirm the 4 digit code given by the customer: the visit becomes Atendiendo")
    @PostMapping(value = "/{appointmentId}/code-confirmations", consumes = APPLICATION_JSON_VALUE)
    public ResponseEntity<AppointmentResource> confirmCode(@PathVariable Long appointmentId,
                                                           @Valid @RequestBody ConfirmVisitCodeResource resource) {
        var technicianId = workforceContextFacade.currentActor().technicianId();
        return ResponseEntity.ok(toResource(commandService.handle(new ConfirmVisitCodeCommand(appointmentId, technicianId, resource.code()))));
    }

    @Operation(summary = "Mark the visit as attended")
    @PostMapping("/{appointmentId}/completion")
    public ResponseEntity<AppointmentResource> complete(@PathVariable Long appointmentId) {
        var technicianId = workforceContextFacade.currentActor().technicianId();
        return ResponseEntity.ok(toResource(commandService.handle(new CompleteVisitCommand(appointmentId, technicianId))));
    }

    @Operation(summary = "Nobody answered: mark customer absent")
    @PostMapping("/{appointmentId}/absence")
    public ResponseEntity<AppointmentResource> absent(@PathVariable Long appointmentId) {
        var technicianId = workforceContextFacade.currentActor().technicianId();
        return ResponseEntity.ok(toResource(commandService.handle(new MarkCustomerAbsentCommand(appointmentId, technicianId))));
    }

    private Appointment findOwn(Long appointmentId) {
        var technicianId = workforceContextFacade.currentActor().technicianId();
        var appointment = queryService.handle(new GetAppointmentByIdQuery(appointmentId))
                .orElseThrow(() -> new ResourceNotFoundException("Visita no encontrada: " + appointmentId));
        if (!technicianId.equals(appointment.getTechnicianId()))
            throw new ForbiddenOperationException("Esta visita no está asignada a ti");
        return appointment;
    }

    private AppointmentResource toResource(Appointment appointment) {
        return AppointmentResourceFromEntityAssembler.toResourceFromEntity(appointment,
                id -> workforceContextFacade.fetchTechnician(id).map(TechnicianSnapshot::fullName).orElse(null), false);
    }
}
