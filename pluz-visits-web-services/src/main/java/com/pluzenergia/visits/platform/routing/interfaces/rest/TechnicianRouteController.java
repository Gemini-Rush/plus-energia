package com.pluzenergia.visits.platform.routing.interfaces.rest;

import com.pluzenergia.visits.platform.routing.domain.model.commands.ReorderRouteCommand;
import com.pluzenergia.visits.platform.routing.domain.model.commands.StartRouteCommand;
import com.pluzenergia.visits.platform.routing.domain.model.queries.GetRouteChangesByTechnicianQuery;
import com.pluzenergia.visits.platform.routing.domain.model.queries.GetTechnicianRouteQuery;
import com.pluzenergia.visits.platform.routing.domain.services.RouteCommandService;
import com.pluzenergia.visits.platform.routing.domain.services.RouteQueryService;
import com.pluzenergia.visits.platform.routing.interfaces.rest.resources.ReorderRouteResource;
import com.pluzenergia.visits.platform.routing.interfaces.rest.resources.RouteChangeResource;
import com.pluzenergia.visits.platform.routing.interfaces.rest.resources.TechnicianRouteResource;
import com.pluzenergia.visits.platform.routing.interfaces.rest.transform.RouteResourceAssembler;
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

/** Route of the signed in technician. */
@RestController
@RequestMapping(value = "/api/v1/technicians/me", produces = APPLICATION_JSON_VALUE)
@PreAuthorize("hasRole('TECHNICIAN')")
@Tag(name = "Technician route", description = "Ruta del técnico: paradas ordenadas, iniciar ruta")
public class TechnicianRouteController {

    private final RouteQueryService queryService;
    private final RouteCommandService commandService;
    private final WorkforceContextFacade workforceContextFacade;
    private final Clock clock;

    public TechnicianRouteController(RouteQueryService queryService, RouteCommandService commandService,
                                     WorkforceContextFacade workforceContextFacade, Clock clock) {
        this.queryService = queryService;
        this.commandService = commandService;
        this.workforceContextFacade = workforceContextFacade;
        this.clock = clock;
    }

    @Operation(summary = "My route for a date (default today), stops sorted")
    @GetMapping("/route")
    public ResponseEntity<TechnicianRouteResource> myRoute(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        var technicianId = workforceContextFacade.currentActor().technicianId();
        var day = date != null ? date : LocalDate.now(clock);
        return ResponseEntity.ok(RouteResourceAssembler.toResource(queryService.handle(new GetTechnicianRouteQuery(technicianId, day))));
    }

    @Operation(summary = "Start today's route: the first customer receives 'en camino' with ETA and code")
    @PostMapping("/route/start")
    public ResponseEntity<TechnicianRouteResource> start() {
        var technicianId = workforceContextFacade.currentActor().technicianId();
        commandService.handle(new StartRouteCommand(technicianId));
        return ResponseEntity.ok(RouteResourceAssembler.toResource(
                queryService.handle(new GetTechnicianRouteQuery(technicianId, LocalDate.now(clock)))));
    }

    @Operation(summary = "Put my pending visits of today in the order I choose. The map and the ETAs follow it")
    @PutMapping(value = "/route/order", consumes = APPLICATION_JSON_VALUE)
    public ResponseEntity<TechnicianRouteResource> reorder(@Valid @RequestBody ReorderRouteResource resource) {
        var technicianId = workforceContextFacade.currentActor().technicianId();
        commandService.handle(new ReorderRouteCommand(technicianId, resource.appointmentIds()));
        return ResponseEntity.ok(RouteResourceAssembler.toResource(
                queryService.handle(new GetTechnicianRouteQuery(technicianId, LocalDate.now(clock)))));
    }

    @Operation(summary = "Automatic changes applied to my route")
    @GetMapping("/route-changes")
    public ResponseEntity<List<RouteChangeResource>> myChanges(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        var technicianId = workforceContextFacade.currentActor().technicianId();
        var day = date != null ? date : LocalDate.now(clock);
        return ResponseEntity.ok(queryService.handle(new GetRouteChangesByTechnicianQuery(technicianId, day)).stream()
                .map(RouteResourceAssembler::toResource).toList());
    }
}
