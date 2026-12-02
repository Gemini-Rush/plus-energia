package com.pluzenergia.visits.platform.workforce.interfaces.rest;

import com.pluzenergia.visits.platform.shared.domain.exceptions.ResourceNotFoundException;
import com.pluzenergia.visits.platform.workforce.domain.model.queries.GetContractorByIdQuery;
import com.pluzenergia.visits.platform.workforce.domain.model.queries.GetTechnicianByIdQuery;
import com.pluzenergia.visits.platform.workforce.domain.model.queries.GetTechniciansByContractorIdQuery;
import com.pluzenergia.visits.platform.workforce.domain.services.WorkforceQueryService;
import com.pluzenergia.visits.platform.workforce.interfaces.acl.WorkforceContextFacade;
import com.pluzenergia.visits.platform.workforce.interfaces.rest.resources.TechnicianResource;
import com.pluzenergia.visits.platform.workforce.interfaces.rest.transform.TechnicianResourceFromEntityAssembler;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

@RestController
@RequestMapping(value = "/api/v1/technicians", produces = APPLICATION_JSON_VALUE)
@Tag(name = "Technicians", description = "Técnicos del contratista")
public class TechniciansController {

    private final WorkforceQueryService queryService;
    private final WorkforceContextFacade workforceContextFacade;

    public TechniciansController(WorkforceQueryService queryService, WorkforceContextFacade workforceContextFacade) {
        this.queryService = queryService;
        this.workforceContextFacade = workforceContextFacade;
    }

    @Operation(summary = "List the technicians of the coordinator's contractor")
    @GetMapping
    @PreAuthorize("hasRole('CONTRACTOR')")
    public ResponseEntity<List<TechnicianResource>> getAll() {
        var actor = workforceContextFacade.currentActor();
        var contractorName = contractorName(actor.contractorId());
        var technicians = queryService.handle(new GetTechniciansByContractorIdQuery(actor.contractorId())).stream()
                .map(t -> TechnicianResourceFromEntityAssembler.toResourceFromEntity(t, contractorName)).toList();
        return ResponseEntity.ok(technicians);
    }

    @Operation(summary = "Get the technician profile of the signed in technician")
    @GetMapping("/me")
    @PreAuthorize("hasRole('TECHNICIAN')")
    public ResponseEntity<TechnicianResource> getMe() {
        var actor = workforceContextFacade.currentActor();
        return ResponseEntity.ok(findResource(actor.technicianId()));
    }

    @Operation(summary = "Get a technician by id")
    @GetMapping("/{technicianId}")
    @PreAuthorize("hasRole('CONTRACTOR')")
    public ResponseEntity<TechnicianResource> getById(@PathVariable Long technicianId) {
        return ResponseEntity.ok(findResource(technicianId));
    }

    private TechnicianResource findResource(Long technicianId) {
        var technician = queryService.handle(new GetTechnicianByIdQuery(technicianId))
                .orElseThrow(() -> new ResourceNotFoundException("Técnico no encontrado: " + technicianId));
        return TechnicianResourceFromEntityAssembler.toResourceFromEntity(technician, contractorName(technician.getContractorId()));
    }

    private String contractorName(Long contractorId) {
        return queryService.handle(new GetContractorByIdQuery(contractorId)).map(c -> c.getName()).orElse("");
    }
}
