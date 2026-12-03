package com.pluzenergia.visits.platform.routing.domain.model.aggregates;

import com.pluzenergia.visits.platform.shared.domain.model.aggregates.AuditableAbstractAggregateRoot;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Daily route of a technician. It exists once the technician presses "Iniciar ruta". */
@Getter
@Entity
@Table(name = "technician_routes", uniqueConstraints = @UniqueConstraint(columnNames = {"technician_id", "route_date"}))
@NoArgsConstructor
public class TechnicianRoute extends AuditableAbstractAggregateRoot<TechnicianRoute> {

    @Column(nullable = false)
    private Long technicianId;

    @Column(nullable = false)
    private LocalDate routeDate;

    private Instant startedAt;

    /** Appointment ids in the order the technician chose for the waiting visits. Empty: the planner decides. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "technician_route_manual_order", joinColumns = @JoinColumn(name = "route_id"))
    @OrderColumn(name = "position")
    @Column(name = "appointment_id")
    private List<Long> manualOrder = new ArrayList<>();

    public TechnicianRoute(Long technicianId, LocalDate routeDate) {
        if (technicianId == null || routeDate == null) throw new IllegalArgumentException("Technician and date are required");
        this.technicianId = technicianId;
        this.routeDate = routeDate;
    }

    /** Returns true when the route was started by this call. */
    public boolean start(Instant now) {
        if (startedAt != null) return false;
        this.startedAt = now;
        return true;
    }

    public void chooseOrder(List<Long> appointmentIds) {
        this.manualOrder.clear();
        this.manualOrder.addAll(appointmentIds);
    }

    public boolean isStarted() { return startedAt != null; }
}
