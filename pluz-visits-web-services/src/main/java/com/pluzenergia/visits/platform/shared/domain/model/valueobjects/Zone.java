package com.pluzenergia.visits.platform.shared.domain.model.valueobjects;

/** Operating zones of the contractor. */
public enum Zone {
    PANAMERICANA("Panamericana"),
    COLONIAL("Colonial"),
    NORTE_CHICO("Norte Chico");

    private final String label;

    Zone(String label) { this.label = label; }

    public String label() { return label; }
}
