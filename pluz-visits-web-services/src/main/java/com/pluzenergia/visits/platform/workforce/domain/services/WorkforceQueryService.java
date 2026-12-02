package com.pluzenergia.visits.platform.workforce.domain.services;

import com.pluzenergia.visits.platform.workforce.domain.model.aggregates.Contractor;
import com.pluzenergia.visits.platform.workforce.domain.model.aggregates.Technician;
import com.pluzenergia.visits.platform.workforce.domain.model.queries.*;

import java.util.List;
import java.util.Optional;

public interface WorkforceQueryService {
    Optional<Technician> handle(GetTechnicianByIdQuery query);
    Optional<Technician> handle(GetTechnicianByUserIdQuery query);
    List<Technician> handle(GetTechniciansByContractorIdQuery query);
    Optional<Contractor> handle(GetContractorByIdQuery query);
    Optional<Contractor> handle(GetContractorByCoordinatorUserIdQuery query);
}
