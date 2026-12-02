package com.pluzenergia.visits.platform.workforce.application.acl;

import com.pluzenergia.visits.platform.iam.interfaces.acl.IamContextFacade;
import com.pluzenergia.visits.platform.shared.domain.exceptions.ForbiddenOperationException;
import com.pluzenergia.visits.platform.workforce.domain.model.aggregates.Technician;
import com.pluzenergia.visits.platform.workforce.infrastructure.persistence.jpa.repositories.ContractorRepository;
import com.pluzenergia.visits.platform.workforce.interfaces.acl.ActorContext;
import com.pluzenergia.visits.platform.workforce.domain.model.queries.*;
import com.pluzenergia.visits.platform.workforce.domain.services.WorkforceQueryService;
import com.pluzenergia.visits.platform.workforce.interfaces.acl.TechnicianSnapshot;
import com.pluzenergia.visits.platform.workforce.interfaces.acl.WorkforceContextFacade;
import org.springframework.stereotype.Service;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

@Service
public class WorkforceContextFacadeImpl implements WorkforceContextFacade {
    private final WorkforceQueryService queryService;
    private final IamContextFacade iamContextFacade;
    private final ContractorRepository contractorRepository;

    public WorkforceContextFacadeImpl(WorkforceQueryService queryService, IamContextFacade iamContextFacade,
                                      ContractorRepository contractorRepository) {
        this.queryService = queryService;
        this.iamContextFacade = iamContextFacade;
        this.contractorRepository = contractorRepository;
    }

    @Override
    public ActorContext currentActor() {
        var userId = iamContextFacade.currentUserId()
                .orElseThrow(() -> new ForbiddenOperationException("Usuario no autenticado"));
        var role = iamContextFacade.currentUserRole().orElse("");
        Long contractorId = null;
        Long technicianId = null;
        if ("CONTRACTOR".equals(role)) {
            contractorId = fetchContractorIdByCoordinatorUserId(userId)
                    .orElseThrow(() -> new ForbiddenOperationException("El coordinador no tiene un contratista asignado"));
        } else if ("TECHNICIAN".equals(role)) {
            var technician = fetchTechnicianByUserId(userId)
                    .orElseThrow(() -> new ForbiddenOperationException("El usuario no tiene perfil de técnico"));
            technicianId = technician.id();
            contractorId = technician.contractorId();
        }
        return new ActorContext(userId, role, contractorId, technicianId);
    }

    @Override
    public Optional<Long> fetchDefaultContractorId() {
        return contractorRepository.findAll().stream().map(c -> c.getId()).sorted().findFirst();
    }

    @Override
    public Optional<TechnicianSnapshot> fetchTechnician(Long technicianId) {
        return queryService.handle(new GetTechnicianByIdQuery(technicianId)).map(WorkforceContextFacadeImpl::toSnapshot);
    }

    @Override
    public Optional<TechnicianSnapshot> fetchTechnicianByUserId(Long userId) {
        return queryService.handle(new GetTechnicianByUserIdQuery(userId)).map(WorkforceContextFacadeImpl::toSnapshot);
    }

    @Override
    public List<TechnicianSnapshot> fetchTechniciansByContractor(Long contractorId) {
        return queryService.handle(new GetTechniciansByContractorIdQuery(contractorId)).stream()
                .map(WorkforceContextFacadeImpl::toSnapshot).toList();
    }

    @Override
    public Optional<Long> fetchContractorIdByCoordinatorUserId(Long userId) {
        return queryService.handle(new GetContractorByCoordinatorUserIdQuery(userId)).map(c -> c.getId());
    }

    private static TechnicianSnapshot toSnapshot(Technician t) {
        return new TechnicianSnapshot(t.getId(), t.getFullName(), t.getUserId(), t.getContractorId(), t.getZone(),
                EnumSet.copyOf(t.getLanguages()), t.getBase());
    }
}
