package com.pluzenergia.visits.platform.routing.infrastructure.persistence.jpa.repositories;

import com.pluzenergia.visits.platform.routing.domain.model.aggregates.RouteChange;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface RouteChangeRepository extends JpaRepository<RouteChange, Long> {
    List<RouteChange> findByContractorIdAndRouteDateOrderByCreatedAtDesc(Long contractorId, LocalDate routeDate);
    List<RouteChange> findByTechnicianIdAndRouteDateOrderByCreatedAtDesc(Long technicianId, LocalDate routeDate);
}
