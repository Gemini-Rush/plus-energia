package com.pluzenergia.visits.platform.workforce.domain.services;

import com.pluzenergia.visits.platform.workforce.domain.model.aggregates.Contractor;
import com.pluzenergia.visits.platform.workforce.domain.model.aggregates.Technician;
import com.pluzenergia.visits.platform.workforce.domain.model.commands.RegisterContractorCommand;
import com.pluzenergia.visits.platform.workforce.domain.model.commands.RegisterTechnicianCommand;

public interface WorkforceCommandService {
    Contractor handle(RegisterContractorCommand command);
    Technician handle(RegisterTechnicianCommand command);
}
