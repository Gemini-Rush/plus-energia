package com.pluzenergia.visits.platform.routing.interfaces.rest;

import com.pluzenergia.visits.platform.routing.domain.model.queries.GetContractorRoutesQuery;
import com.pluzenergia.visits.platform.routing.domain.model.queries.GetRouteChangesByContractorQuery;
import com.pluzenergia.visits.platform.routing.domain.model.queries.GetTechnicianRouteQuery;
import com.pluzenergia.visits.platform.routing.domain.services.RouteQueryService;
import com.pluzenergia.visits.platform.routing.interfaces.rest.resources.RouteChangeResource;
import com.pluzenergia.visits.platform.routing.interfaces.rest.resources.TechnicianRouteResource;
import com.pluzenergia.visits.platform.routing.interfaces.rest.transform.RouteResourceAssembler;
import com.pluzenergia.visits.platform.shared.domain.exceptions.ForbiddenOperationException;
import com.pluzenergia.visits.platform.workforce.interfaces.acl.WorkforceContextFacade;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

/** Routes of the day for the contractor panel. */
@RestController
@RequestMapping(value = "/api/v1", produces = APPLICATION_JSON_VALUE)
@PreAuthorize("hasRole('CONTRACTOR')")
@Tag(name = "Routes", description = "Rutas del día por técnico y cambios automáticos")
public class RoutesController {

    private final RouteQueryService queryService;
    private final WorkforceContextFacade workforceContextFacade;
    private final Clock clock;

    public RoutesController(RouteQueryService queryService, WorkforceContextFacade workforceContextFacade, Clock clock) {
        this.queryService = queryService;
        this.workforceContextFacade = workforceContextFacade;
        this.clock = clock;
    }

    @Operation(summary = "Routes of all technicians with visits on a date (default today)")
    @GetMapping("/routes")
    public ResponseEntity<List<TechnicianRouteResource>> routes(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        var actor = workforceContextFacade.currentActor();
        return ResponseEntity.ok(queryService.handle(new GetContractorRoutesQuery(actor.contractorId(), dateOrToday(date)))
                .stream().map(RouteResourceAssembler::toResource).toList());
    }

    @Operation(summary = "Route of one technician")
    @GetMapping("/routes/technicians/{technicianId}")
    public ResponseEntity<TechnicianRouteResource> technicianRoute(@PathVariable Long technicianId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        var actor = workforceContextFacade.currentActor();
        var technician = workforceContextFacade.fetchTechnician(technicianId)
                .filter(t -> t.contractorId().equals(actor.contractorId()))
                .orElseThrow(() -> new ForbiddenOperationException("El técnico no pertenece a tu contratista"));
        return ResponseEntity.ok(RouteResourceAssembler.toResource(
                queryService.handle(new GetTechnicianRouteQuery(technician.id(), dateOrToday(date)))));
    }

    @Operation(summary = "Automatic route changes of a date (reschedules, cancellations, reassignments)")
    @GetMapping("/route-changes")
    public ResponseEntity<List<RouteChangeResource>> changes(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        var actor = workforceContextFacade.currentActor();
        return ResponseEntity.ok(queryService.handle(new GetRouteChangesByContractorQuery(actor.contractorId(), dateOrToday(date)))
                .stream().map(RouteResourceAssembler::toResource).toList());
    }

    private LocalDate dateOrToday(LocalDate date) { return date != null ? date : LocalDate.now(clock); }
}
