package com.pluzenergia.visits.platform.analytics.interfaces.rest;

import com.pluzenergia.visits.platform.analytics.application.internal.queryservices.IndicatorsQueryService;
import com.pluzenergia.visits.platform.analytics.domain.model.queries.GetContractorIndicatorsQuery;
import com.pluzenergia.visits.platform.analytics.domain.model.queries.GetTechnicianIndicatorsQuery;
import com.pluzenergia.visits.platform.analytics.domain.model.valueobjects.Period;
import com.pluzenergia.visits.platform.analytics.interfaces.rest.resources.ContractorIndicatorsResource;
import com.pluzenergia.visits.platform.analytics.interfaces.rest.resources.TechnicianIndicatorsResource;
import com.pluzenergia.visits.platform.workforce.interfaces.acl.WorkforceContextFacade;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Clock;
import java.time.LocalDate;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@RestController
@RequestMapping(value = "/api/v1", produces = APPLICATION_JSON_VALUE)
@Tag(name = "Indicators", description = "Indicadores en vivo: atendidos, ausentes, presencia del cliente vs. meta 80 %")
public class IndicatorsController {

    private final IndicatorsQueryService queryService;
    private final WorkforceContextFacade workforceContextFacade;
    private final Clock clock;

    public IndicatorsController(IndicatorsQueryService queryService, WorkforceContextFacade workforceContextFacade, Clock clock) {
        this.queryService = queryService;
        this.workforceContextFacade = workforceContextFacade;
        this.clock = clock;
    }

    @Operation(summary = "Contractor indicators for a day or a week")
    @GetMapping("/indicators")
    @PreAuthorize("hasRole('CONTRACTOR')")
    public ResponseEntity<ContractorIndicatorsResource> contractor(
            @RequestParam(defaultValue = "DAY") String period,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        var actor = workforceContextFacade.currentActor();
        return ResponseEntity.ok(queryService.handle(new GetContractorIndicatorsQuery(actor.contractorId(),
                Period.valueOf(period.toUpperCase()), date != null ? date : LocalDate.now(clock))));
    }

    @Operation(summary = "Indicators of the signed in technician")
    @GetMapping("/technicians/me/indicators")
    @PreAuthorize("hasRole('TECHNICIAN')")
    public ResponseEntity<TechnicianIndicatorsResource> technician(
            @RequestParam(defaultValue = "DAY") String period,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        var actor = workforceContextFacade.currentActor();
        return ResponseEntity.ok(queryService.handle(new GetTechnicianIndicatorsQuery(actor.technicianId(),
                actor.contractorId(), Period.valueOf(period.toUpperCase()), date != null ? date : LocalDate.now(clock))));
    }
}
