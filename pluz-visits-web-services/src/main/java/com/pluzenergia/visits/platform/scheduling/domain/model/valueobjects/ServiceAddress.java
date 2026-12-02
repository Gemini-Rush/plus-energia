package com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects;

import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Zone;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

/** Address of the property (predio) that will be inspected. */
@Embeddable
public record ServiceAddress(
        @Column(name = "street", nullable = false, length = 160) String street,
        @Column(name = "reference", length = 200) String reference,
        @Column(name = "district", length = 80) String district,
        @Enumerated(EnumType.STRING) @Column(name = "zone", nullable = false, length = 30) Zone zone) {

    public ServiceAddress {
        if (street == null || street.isBlank()) throw new IllegalArgumentException("Street is required");
        if (zone == null) throw new IllegalArgumentException("Zone is required");
    }
}
