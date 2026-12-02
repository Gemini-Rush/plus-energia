package com.pluzenergia.visits.platform.shared.domain.model.valueobjects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/**
 * Geographic point (WGS84).
 */
@Embeddable
public record GeoLocation(
        @Column(name = "latitude") Double latitude,
        @Column(name = "longitude") Double longitude) {

    private static final double EARTH_RADIUS_KM = 6371.0;

    public GeoLocation {
        if (latitude == null || longitude == null)
            throw new IllegalArgumentException("Latitude and longitude are required");
        if (latitude < -90 || latitude > 90) throw new IllegalArgumentException("Invalid latitude");
        if (longitude < -180 || longitude > 180) throw new IllegalArgumentException("Invalid longitude");
    }

    /** Great-circle distance in kilometers (haversine). */
    public double distanceKmTo(GeoLocation other) {
        double dLat = Math.toRadians(other.latitude - latitude);
        double dLng = Math.toRadians(other.longitude - longitude);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(latitude)) * Math.cos(Math.toRadians(other.latitude))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return EARTH_RADIUS_KM * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
