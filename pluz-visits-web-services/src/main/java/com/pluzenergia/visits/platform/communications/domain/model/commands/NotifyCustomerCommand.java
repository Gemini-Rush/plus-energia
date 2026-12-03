package com.pluzenergia.visits.platform.communications.domain.model.commands;

import com.pluzenergia.visits.platform.communications.domain.model.valueobjects.NotificationKind;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** data: extra fields for the WhatsApp assistant (see OutgoingWhatsApp); empty when the kind needs none. */
public record NotifyCustomerCommand(Long appointmentId, NotificationKind kind, String body, Map<String, Object> data) {
    public NotifyCustomerCommand {
        data = data == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(data));
    }

    public NotifyCustomerCommand(Long appointmentId, NotificationKind kind, String body) {
        this(appointmentId, kind, body, Map.of());
    }
}
