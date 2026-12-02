package com.pluzenergia.visits.platform.workforce.domain.model.aggregates;

import com.pluzenergia.visits.platform.shared.domain.model.aggregates.AuditableAbstractAggregateRoot;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Contractor company that performs feasibility visits for Pluz Energía. */
@Getter
@Entity
@Table(name = "contractors")
@NoArgsConstructor
public class Contractor extends AuditableAbstractAggregateRoot<Contractor> {

    @Column(nullable = false, length = 120)
    private String name;

    /** User id of the route coordinator that operates the web panel. */
    @Column(nullable = false)
    private Long coordinatorUserId;

    public Contractor(String name, Long coordinatorUserId) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("Contractor name is required");
        if (coordinatorUserId == null) throw new IllegalArgumentException("Coordinator user is required");
        this.name = name.trim();
        this.coordinatorUserId = coordinatorUserId;
    }
}
