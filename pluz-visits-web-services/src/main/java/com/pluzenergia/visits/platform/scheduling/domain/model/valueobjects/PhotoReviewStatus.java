package com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects;

/** Result of the AI review of a photo. The AI only checks the photo, it never decides feasibility. */
public enum PhotoReviewStatus {
    REVISADA_IA("Revisada por IA"),
    RECHAZADA_IA("Rechazada por IA");

    private final String label;
    PhotoReviewStatus(String label) { this.label = label; }
    public String label() { return label; }
}
