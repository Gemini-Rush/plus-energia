package com.pluzenergia.visits.platform.communications.infrastructure.messaging.whatsapp;

import com.pluzenergia.visits.platform.communications.application.internal.outboundservices.messaging.OutgoingWhatsApp;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class HttpWhatsAppGatewayTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-02T15:00:00Z"), ZoneOffset.UTC);
    private static final String PATH = "/api/v1/whatsapp/outbound";

    private final AtomicReference<String> lastBody = new AtomicReference<>();
    private final AtomicReference<String> lastMethod = new AtomicReference<>();
    private final AtomicReference<String> lastContentType = new AtomicReference<>();
    private volatile int responseStatus = 200;
    private volatile long delayMillis = 0;
    private HttpServer server;

    @BeforeEach
    void startFakeAssistant() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext(PATH, exchange -> {
            lastMethod.set(exchange.getRequestMethod());
            lastContentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
            lastBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            sleep(delayMillis);
            exchange.sendResponseHeaders(responseStatus, -1);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopFakeAssistant() {
        server.stop(0);
    }

    @Test
    void postsTheMessageWithItsContextAsJson() {
        var data = new LinkedHashMap<String, Object>();
        data.put("visitCode", "4827");
        data.put("etaMinutes", 15);
        data.put("technicianName", "Carlos Ramos");
        gateway(url()).send(new OutgoingWhatsApp("987111222", "Tu técnico \"Carlos\" va en camino", 42L,
                "ON_THE_WAY", OutgoingWhatsApp.ORIGIN_PLUZ, data));

        assertThat(lastMethod.get()).isEqualTo("POST");
        assertThat(lastContentType.get()).startsWith("application/json");
        var body = JsonMapper.builder().build().readTree(lastBody.get());
        assertThat(body.get("phone").asString()).isEqualTo("987111222");
        assertThat(body.get("text").asString()).isEqualTo("Tu técnico \"Carlos\" va en camino");
        assertThat(body.get("sentAt").asString()).isEqualTo("2026-12-02T15:00:00Z");
        assertThat(body.get("appointmentId").asLong()).isEqualTo(42L);
        assertThat(body.get("kind").asString()).isEqualTo("ON_THE_WAY");
        assertThat(body.get("origin").asString()).isEqualTo("pluz");
        assertThat(body.get("data").get("visitCode").asString()).isEqualTo("4827");
        assertThat(body.get("data").get("etaMinutes").asInt()).isEqualTo(15);
        assertThat(body.get("data").get("technicianName").asString()).isEqualTo("Carlos Ramos");
    }

    @Test
    void aTechnicianChatMessageGoesWithTecnicoOriginAndEmptyData() {
        gateway(url()).send(new OutgoingWhatsApp("987111222", "Ya llegué", 42L,
                OutgoingWhatsApp.TECHNICIAN_CHAT, OutgoingWhatsApp.ORIGIN_TECHNICIAN, Map.of()));

        var body = JsonMapper.builder().build().readTree(lastBody.get());
        assertThat(body.get("kind").asString()).isEqualTo("TECHNICIAN_CHAT");
        assertThat(body.get("origin").asString()).isEqualTo("tecnico");
        assertThat(body.get("data").isObject()).isTrue();
        assertThat(body.get("data").isEmpty()).isTrue();
    }

    @Test
    void anErrorResponseOnlyLogsAWarning() {
        responseStatus = 500;

        assertThatCode(() -> gateway(url()).send(message("hola"))).doesNotThrowAnyException();
        assertThat(lastBody.get()).contains("\"phone\":\"987111222\"");
    }

    @Test
    void anUnreachableAssistantDoesNotThrow() {
        var unreachable = url();
        server.stop(0);

        assertThatCode(() -> gateway(unreachable).send(message("hola"))).doesNotThrowAnyException();
    }

    @Test
    void aSlowAssistantIsAbandonedAfterTwoSeconds() {
        delayMillis = 4_000;
        var started = System.nanoTime();

        assertThatCode(() -> gateway(url()).send(message("hola"))).doesNotThrowAnyException();
        assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofSeconds(4));
    }

    private static OutgoingWhatsApp message(String text) {
        return new OutgoingWhatsApp("987111222", text, 1L, "VISIT_STARTED", OutgoingWhatsApp.ORIGIN_PLUZ, Map.of());
    }

    private HttpWhatsAppGateway gateway(String url) {
        return new HttpWhatsAppGateway(HttpClient.newHttpClient(), URI.create(url), JsonMapper.builder().build(), CLOCK);
    }

    private String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + PATH;
    }

    private static void sleep(long millis) {
        if (millis <= 0) return;
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
