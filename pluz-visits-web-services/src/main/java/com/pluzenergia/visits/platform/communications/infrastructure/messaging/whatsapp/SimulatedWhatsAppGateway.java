package com.pluzenergia.visits.platform.communications.infrastructure.messaging.whatsapp;

import com.pluzenergia.visits.platform.communications.application.internal.outboundservices.messaging.WhatsAppGateway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * The WhatsApp assistant is out of scope: messages are only logged and stored in the outbox
 * (customer_notifications) so the panel can show what the customer received.
 */
@Component
public class SimulatedWhatsAppGateway implements WhatsAppGateway {
    private static final Logger LOG = LoggerFactory.getLogger(SimulatedWhatsAppGateway.class);

    @Override
    public void send(String phone, String body) {
        LOG.info("[WhatsApp simulado] -> {}: {}", phone, body);
    }
}
