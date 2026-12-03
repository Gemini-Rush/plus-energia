package com.pluzenergia.visits.platform.communications.infrastructure.messaging.whatsapp;

import com.pluzenergia.visits.platform.communications.application.internal.outboundservices.messaging.OutgoingWhatsApp;
import com.pluzenergia.visits.platform.communications.application.internal.outboundservices.messaging.WhatsAppGateway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * The WhatsApp assistant is out of scope: messages are only logged and stored in the outbox
 * (customer_notifications) so the panel can show what the customer received. Default gateway; see HttpWhatsAppGateway.
 */
@Component
@ConditionalOnProperty(name = "app.whatsapp.gateway", havingValue = "simulated", matchIfMissing = true)
public class SimulatedWhatsAppGateway implements WhatsAppGateway {
    private static final Logger LOG = LoggerFactory.getLogger(SimulatedWhatsAppGateway.class);

    @Override
    public void send(OutgoingWhatsApp message) {
        LOG.info("[WhatsApp simulado] -> {}: {}", message.phone(), message.text());
    }
}
