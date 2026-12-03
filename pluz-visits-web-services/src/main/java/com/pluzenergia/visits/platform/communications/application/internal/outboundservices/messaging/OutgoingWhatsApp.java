package com.pluzenergia.visits.platform.communications.application.internal.outboundservices.messaging;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A WhatsApp message to the customer with the context the assistant needs.
 *
 * @param kind   a NotificationKind name, or {@link #TECHNICIAN_CHAT} for text written by the technician
 * @param origin {@link #ORIGIN_TECHNICIAN} for TECHNICIAN_CHAT, {@link #ORIGIN_PLUZ} otherwise
 * @param data   extra fields per kind (ON_THE_WAY: visitCode, etaMinutes, technicianName); empty otherwise
 */
public record OutgoingWhatsApp(String phone, String text, Long appointmentId, String kind, String origin,
                               Map<String, Object> data) {
    public static final String TECHNICIAN_CHAT = "TECHNICIAN_CHAT";
    public static final String ORIGIN_TECHNICIAN = "tecnico";
    public static final String ORIGIN_PLUZ = "pluz";

    public OutgoingWhatsApp {
        data = data == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(data));
    }
}
