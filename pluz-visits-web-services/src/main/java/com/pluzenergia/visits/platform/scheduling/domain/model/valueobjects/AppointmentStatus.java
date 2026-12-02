package com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects;

import java.util.EnumSet;
import java.util.Set;

/** Lifecycle of a feasibility visit appointment. */
public enum AppointmentStatus {
    PENDIENTE("Pendiente"),
    CONFIRMADO("Confirmado"),
    REPROGRAMADO("Reprogramado"),
    NO_CONTACTADO("No contactado"),
    CANCELADO("Cancelado"),
    ATENDIENDO("Atendiendo"),
    ATENDIDO("Atendido"),
    AUSENTE("Cliente ausente");

    /** States in which the customer can still reschedule (business rule from the prototype). */
    public static final Set<AppointmentStatus> RESCHEDULABLE = EnumSet.of(PENDIENTE, CONFIRMADO, REPROGRAMADO);
    /** States with a confirmed date waiting to be visited. */
    public static final Set<AppointmentStatus> SCHEDULED = EnumSet.of(CONFIRMADO, REPROGRAMADO);
    /** Final states. */
    public static final Set<AppointmentStatus> CLOSED = EnumSet.of(ATENDIDO, AUSENTE, CANCELADO);

    private final String label;

    AppointmentStatus(String label) { this.label = label; }

    public String label() { return label; }

    public boolean isClosed() { return CLOSED.contains(this); }
}
