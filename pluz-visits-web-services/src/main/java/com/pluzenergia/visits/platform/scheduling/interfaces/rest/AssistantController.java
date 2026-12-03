package com.pluzenergia.visits.platform.scheduling.interfaces.rest;

import com.pluzenergia.visits.platform.scheduling.domain.model.queries.GetAssistantAppointmentsQuery;
import com.pluzenergia.visits.platform.scheduling.domain.model.queries.GetAvailabilityQuery;
import com.pluzenergia.visits.platform.scheduling.domain.services.AppointmentQueryService;
import com.pluzenergia.visits.platform.scheduling.interfaces.rest.resources.AppointmentResource;
import com.pluzenergia.visits.platform.scheduling.interfaces.rest.resources.AvailabilitySlotResource;
import com.pluzenergia.visits.platform.scheduling.interfaces.rest.transform.AppointmentResourceFromEntityAssembler;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Zone;
import com.pluzenergia.visits.platform.workforce.interfaces.acl.TechnicianSnapshot;
import com.pluzenergia.visits.platform.workforce.interfaces.acl.WorkforceContextFacade;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.function.Function;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

/** Reads used by the WhatsApp assistant: free visit blocks and the open appointments of a phone number. */
@RestController
@RequestMapping(value = "/api/v1/assistant", produces = APPLICATION_JSON_VALUE)
@Tag(name = "Assistant", description = "Consultas del asistente de WhatsApp: disponibilidad y citas abiertas por teléfono")
public class AssistantController {

    private final AppointmentQueryService queryService;
    private final WorkforceContextFacade workforceContextFacade;

    public AssistantController(AppointmentQueryService queryService, WorkforceContextFacade workforceContextFacade) {
        this.queryService = queryService;
        this.workforceContextFacade = workforceContextFacade;
    }

    @Operation(summary = "Free blocks for a zone: Monday to Friday, 9-11, 11-13, 14-16, 16-18 (only with available > 0)")
    @GetMapping("/availability")
    @PreAuthorize("hasRole('ASSISTANT')")
    public ResponseEntity<List<AvailabilitySlotResource>> availability(
            @RequestParam String zone,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) Integer days) {
        var slots = queryService.handle(new GetAvailabilityQuery(Zone.valueOf(zone.trim().toUpperCase()), from, days));
        return ResponseEntity.ok(slots.stream()
                .map(s -> new AvailabilitySlotResource(s.visitDate(), s.windowStart(), s.windowEnd(), s.capacity(),
                        s.booked(), s.available()))
                .toList());
    }

    @Operation(summary = "Open appointments (not closed) of a phone number, newest first, with the visit code")
    @GetMapping("/appointments")
    @PreAuthorize("hasRole('ASSISTANT')")
    public ResponseEntity<List<AppointmentResource>> openAppointmentsByPhone(@RequestParam String phone) {
        return ResponseEntity.ok(queryService.handle(new GetAssistantAppointmentsQuery(phone)).stream()
                .map(a -> AppointmentResourceFromEntityAssembler.toResourceFromEntity(a, technicianNames(), true))
                .toList());
    }

    private Function<Long, String> technicianNames() {
        return id -> workforceContextFacade.fetchTechnician(id).map(TechnicianSnapshot::fullName).orElse(null);
    }
}
