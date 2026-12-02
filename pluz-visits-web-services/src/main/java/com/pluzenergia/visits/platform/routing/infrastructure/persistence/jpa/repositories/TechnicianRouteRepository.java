package com.pluzenergia.visits.platform.routing.infrastructure.persistence.jpa.repositories;

import com.pluzenergia.visits.platform.routing.domain.model.aggregates.TechnicianRoute;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Optional;

@Repository
public interface TechnicianRouteRepository extends JpaRepository<TechnicianRoute, Long> {
    Optional<TechnicianRoute> findByTechnicianIdAndRouteDate(Long technicianId, LocalDate routeDate);
}
