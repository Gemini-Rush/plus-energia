package com.pluzenergia.visits.platform.workforce.interfaces.acl;

import java.util.List;
import java.util.Optional;

/** Anti-corruption layer exposed by Workforce to other bounded contexts. */
public interface WorkforceContextFacade {
    Optional<TechnicianSnapshot> fetchTechnician(Long technicianId);
    Optional<TechnicianSnapshot> fetchTechnicianByUserId(Long userId);
    List<TechnicianSnapshot> fetchTechniciansByContractor(Long contractorId);
    Optional<Long> fetchContractorIdByCoordinatorUserId(Long userId);

    /** Resolves the caller of the current request (user, role, contractor and technician ids). */
    ActorContext currentActor();

    /** Contractor that receives appointments when the assistant does not specify one. */
    Optional<Long> fetchDefaultContractorId();
}
