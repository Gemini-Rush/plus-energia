package com.pluzenergia.visits.platform.workforce.application.internal.queryservices;

import com.pluzenergia.visits.platform.workforce.domain.model.aggregates.Contractor;
import com.pluzenergia.visits.platform.workforce.domain.model.aggregates.Technician;
import com.pluzenergia.visits.platform.workforce.domain.model.queries.*;
import com.pluzenergia.visits.platform.workforce.domain.services.WorkforceQueryService;
import com.pluzenergia.visits.platform.workforce.infrastructure.persistence.jpa.repositories.ContractorRepository;
import com.pluzenergia.visits.platform.workforce.infrastructure.persistence.jpa.repositories.TechnicianRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@Transactional(readOnly = true)
public class WorkforceQueryServiceImpl implements WorkforceQueryService {
    private final ContractorRepository contractorRepository;
    private final TechnicianRepository technicianRepository;

    public WorkforceQueryServiceImpl(ContractorRepository contractorRepository, TechnicianRepository technicianRepository) {
        this.contractorRepository = contractorRepository;
        this.technicianRepository = technicianRepository;
    }

    @Override public Optional<Technician> handle(GetTechnicianByIdQuery q) { return technicianRepository.findById(q.technicianId()); }
    @Override public Optional<Technician> handle(GetTechnicianByUserIdQuery q) { return technicianRepository.findByUserId(q.userId()); }
    @Override public List<Technician> handle(GetTechniciansByContractorIdQuery q) { return technicianRepository.findByContractorIdOrderByFullNameAsc(q.contractorId()); }
    @Override public Optional<Contractor> handle(GetContractorByIdQuery q) { return contractorRepository.findById(q.contractorId()); }
    @Override public Optional<Contractor> handle(GetContractorByCoordinatorUserIdQuery q) { return contractorRepository.findByCoordinatorUserId(q.userId()); }
}
