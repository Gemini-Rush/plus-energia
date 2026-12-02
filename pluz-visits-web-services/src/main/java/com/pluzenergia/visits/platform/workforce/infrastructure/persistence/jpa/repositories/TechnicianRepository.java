package com.pluzenergia.visits.platform.workforce.infrastructure.persistence.jpa.repositories;

import com.pluzenergia.visits.platform.workforce.domain.model.aggregates.Technician;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TechnicianRepository extends JpaRepository<Technician, Long> {
    Optional<Technician> findByUserId(Long userId);
    List<Technician> findByContractorIdOrderByFullNameAsc(Long contractorId);
}
