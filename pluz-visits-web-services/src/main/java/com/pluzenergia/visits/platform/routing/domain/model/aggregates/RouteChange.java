package com.pluzenergia.visits.platform.routing.domain.model.aggregates;

import com.pluzenergia.visits.platform.routing.domain.model.valueobjects.RouteChangeKind;
import com.pluzenergia.visits.platform.shared.domain.model.aggregates.AuditableAbstractAggregateRoot;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/** Automatic change applied to a route (shown in the contractor panel and as a banner in the app). */
@Getter
@Entity
@Table(name = "route_changes")
@NoArgsConstructor
public class RouteChange extends AuditableAbstractAggregateRoot<RouteChange> {

    @Column(nullable = false)
    private Long contractorId;

    @Column(nullable = false)
    private Long technicianId;

    @Column(nullable = false)
    private LocalDate routeDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RouteChangeKind kind;

    @Column(nullable = false, length = 300)
    private String message;

    public RouteChange(Long contractorId, Long technicianId, LocalDate routeDate, RouteChangeKind kind, String message) {
        this.contractorId = contractorId;
        this.technicianId = technicianId;
        this.routeDate = routeDate;
        this.kind = kind;
        this.message = message;
    }
}
