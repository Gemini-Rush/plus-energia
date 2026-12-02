package com.pluzenergia.visits.platform.communications.application.internal.outboundservices.messaging;

/** Port to the official WhatsApp account of Pluz. */
public interface WhatsAppGateway {
    void send(String phone, String body);
}
