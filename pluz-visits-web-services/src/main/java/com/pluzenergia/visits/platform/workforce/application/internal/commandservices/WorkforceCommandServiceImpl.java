package com.pluzenergia.visits.platform.workforce.application.internal.commandservices;

import com.pluzenergia.visits.platform.shared.domain.exceptions.ResourceNotFoundException;
import com.pluzenergia.visits.platform.workforce.domain.model.aggregates.Contractor;
import com.pluzenergia.visits.platform.workforce.domain.model.aggregates.Technician;
import com.pluzenergia.visits.platform.workforce.domain.model.commands.RegisterContractorCommand;
import com.pluzenergia.visits.platform.workforce.domain.model.commands.RegisterTechnicianCommand;
import com.pluzenergia.visits.platform.workforce.domain.services.WorkforceCommandService;
import com.pluzenergia.visits.platform.workforce.infrastructure.persistence.jpa.repositories.ContractorRepository;
import com.pluzenergia.visits.platform.workforce.infrastructure.persistence.jpa.repositories.TechnicianRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WorkforceCommandServiceImpl implements WorkforceCommandService {
    private final ContractorRepository contractorRepository;
    private final TechnicianRepository technicianRepository;

    public WorkforceCommandServiceImpl(ContractorRepository contractorRepository, TechnicianRepository technicianRepository) {
        this.contractorRepository = contractorRepository;
        this.technicianRepository = technicianRepository;
    }

    @Override
    @Transactional
    public Contractor handle(RegisterContractorCommand command) {
        return contractorRepository.save(new Contractor(command.name(), command.coordinatorUserId()));
    }

    @Override
    @Transactional
    public Technician handle(RegisterTechnicianCommand command) {
        if (!contractorRepository.existsById(command.contractorId()))
            throw new ResourceNotFoundException("Contratista no encontrado: " + command.contractorId());
        return technicianRepository.save(new Technician(command.fullName(), command.userId(), command.contractorId(),
                command.zone(), command.languages(), command.base(), command.phone()));
    }
}
