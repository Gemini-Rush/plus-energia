package com.pluzenergia.visits.platform.communications.infrastructure.messaging.whatsapp;

import com.pluzenergia.visits.platform.communications.application.internal.outboundservices.messaging.OutgoingWhatsApp;
import com.pluzenergia.visits.platform.communications.application.internal.outboundservices.messaging.WhatsAppGateway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;

/**
 * Sends every outgoing message to the WhatsApp assistant: POST {app.whatsapp.url} with
 * {phone, text, sentAt, appointmentId, kind, origin, data}.
 * Active only with app.whatsapp.gateway=http. A failure is logged as a warning and never thrown, so it cannot
 * roll back the transaction that produced the message.
 */
@Component
@ConditionalOnProperty(name = "app.whatsapp.gateway", havingValue = "http")
public class HttpWhatsAppGateway implements WhatsAppGateway {
    private static final Logger LOG = LoggerFactory.getLogger(HttpWhatsAppGateway.class);
    private static final Duration TIMEOUT = Duration.ofSeconds(2);

    private final HttpClient client;
    private final URI endpoint;
    private final ObjectMapper json;
    private final Clock clock;

    @Autowired
    public HttpWhatsAppGateway(@Value("${app.whatsapp.url}") String url, ObjectMapper json, Clock clock) {
        this(HttpClient.newBuilder().connectTimeout(TIMEOUT).build(), URI.create(url), json, clock);
    }

    HttpWhatsAppGateway(HttpClient client, URI endpoint, ObjectMapper json, Clock clock) {
        this.client = client;
        this.endpoint = endpoint;
        this.json = json;
        this.clock = clock;
    }

    @Override
    public void send(OutgoingWhatsApp message) {
        try {
            var fields = new LinkedHashMap<String, Object>();
            fields.put("phone", message.phone());
            fields.put("text", message.text());
            fields.put("sentAt", Instant.now(clock).toString());
            fields.put("appointmentId", message.appointmentId());
            fields.put("kind", message.kind());
            fields.put("origin", message.origin());
            fields.put("data", message.data());
            var payload = json.writeValueAsString(fields);
            var request = HttpRequest.newBuilder(endpoint)
                    .timeout(TIMEOUT)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload))
                    .build();
            var response = client.send(request, HttpResponse.BodyHandlers.discarding());
            if (response.statusCode() / 100 != 2) {
                LOG.warn("El asistente respondió {} al recibir un WhatsApp saliente", response.statusCode());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            LOG.warn("Envío de WhatsApp al asistente interrumpido");
        } catch (IOException | RuntimeException e) {
            LOG.warn("No se pudo enviar el WhatsApp al asistente {}: {}", endpoint, e.toString());
        }
    }
}
