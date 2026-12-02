package com.pluzenergia.visits.platform.iam.domain.model.valueobjects;

/**
 * Platform roles.
 * CONTRACTOR: route coordinator of the contractor (web panel).
 * TECHNICIAN: field technician (mobile app).
 * ASSISTANT: service account used by the WhatsApp assistant integration.
 */
public enum Roles {
    ROLE_CONTRACTOR,
    ROLE_TECHNICIAN,
    ROLE_ASSISTANT;

    public String shortName() { return name().substring("ROLE_".length()); }

    public static Roles fromShortName(String value) {
        return Roles.valueOf("ROLE_" + value.trim().toUpperCase());
    }
}
