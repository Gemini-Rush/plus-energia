package com.pluzenergia.visits.platform.communications.domain.model.valueobjects;

/** WhatsApp notifications sent to the customer by the platform. */
public enum NotificationKind {
    TECHNICIAN_ASSIGNED("Técnico asignado"),
    RESCHEDULED("Cita reprogramada"),
    CANCELLED("Cita cancelada"),
    ON_THE_WAY("Técnico en camino"),
    VISIT_STARTED("Visita en curso"),
    VISIT_ATTENDED("Visita atendida"),
    CUSTOMER_ABSENT("Cliente ausente"),
    CHAT_RELAY("Mensaje del técnico");

    private final String label;
    NotificationKind(String label) { this.label = label; }
    public String label() { return label; }
}
