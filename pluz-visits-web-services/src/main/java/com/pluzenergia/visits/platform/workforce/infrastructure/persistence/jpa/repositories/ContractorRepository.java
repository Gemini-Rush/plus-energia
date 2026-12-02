package com.pluzenergia.visits.platform.workforce.infrastructure.persistence.jpa.repositories;

import com.pluzenergia.visits.platform.workforce.domain.model.aggregates.Contractor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ContractorRepository extends JpaRepository<Contractor, Long> {
    Optional<Contractor> findByCoordinatorUserId(Long coordinatorUserId);
}
