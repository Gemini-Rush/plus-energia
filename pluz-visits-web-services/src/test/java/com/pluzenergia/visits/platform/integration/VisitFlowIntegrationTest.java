package com.pluzenergia.visits.platform.integration;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * End to end flow over HTTP with the demo data:
 * assistant schedules -> contractor assigns -> technician sees it in his route, starts the route,
 * confirms the code and closes the visit -> customer messages and indicators are updated.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class VisitFlowIntegrationTest {

    private static final String PASSWORD = "Pluz2026!";

    @Autowired private MockMvc mvc;
    @Autowired private Clock clock;

    private String contractor;
    private String technician;
    private String assistant;
    private LocalDate today;

    @BeforeEach
    void signIn() throws Exception {
        contractor = token("marco.lara");
        technician = token("carlos.ramos");
        assistant = token("asistente");
        today = LocalDate.now(clock);
    }

    @Test
    void fullVisitFlowFromAssistantToIndicators() throws Exception {
        // 1. The WhatsApp assistant schedules a visit for today.
        var created = call(post("/api/v1/appointments"), assistant, scheduleJson("Elsa Prueba", today, "16:00", "18:00"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMADO"))
                .andExpect(jsonPath("$.visitCode", matchesPattern("\\d{4}")))
                .andReturn().getResponse().getContentAsString();
        int id = JsonPath.read(created, "$.id");
        String code = JsonPath.read(created, "$.visitCode");

        // 2. It shows up in the contractor's "Citas por asignar".
        call(get("/api/v1/appointments?from=" + today + "&to=" + today + "&assigned=false"), contractor, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem(id)))
                .andExpect(jsonPath("$[?(@.id == " + id + ")].visitCode", contains((Object) null)));

        // 3. Suggested technicians: Panamericana + Spanish speakers first.
        var suggestions = call(get("/api/v1/appointments/" + id + "/technician-suggestions"), contractor, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].recommended").value(true))
                .andExpect(jsonPath("$[0].zone").value("PANAMERICANA"))
                .andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> options = JsonPath.read(suggestions, "$");
        int carlosId = options.stream().filter(o -> "Carlos Ramos".equals(o.get("fullName")))
                .map(o -> (Integer) o.get("technicianId")).findFirst().orElseThrow();

        // 4. The contractor assigns Carlos Ramos; the customer gets the WhatsApp with date and technician.
        call(patch("/api/v1/appointments/" + id + "/technician"), contractor, "{\"technicianId\":" + carlosId + "}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.technicianName").value("Carlos Ramos"));
        call(get("/api/v1/appointments/" + id + "/notifications"), contractor, null)
                .andExpect(jsonPath("$[*].kind", hasItem("TECHNICIAN_ASSIGNED")))
                .andExpect(jsonPath("$[0].body", containsString("Te atenderá Carlos Ramos")));

        // 5. Carlos sees it in his route, already ordered, without the visit code.
        call(get("/api/v1/technicians/me/route"), technician, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.technicianName").value("Carlos Ramos"))
                .andExpect(jsonPath("$.stops[*].appointmentId", hasItem(id)))
                .andExpect(jsonPath("$.stops[?(@.appointmentId == " + id + ")].order", everyItem(notNullValue())))
                .andExpect(jsonPath("$.stops[?(@.appointmentId == " + id + ")].estimatedArrival", everyItem(notNullValue())));
        call(get("/api/v1/technicians/me/visits/" + id), technician, null)
                .andExpect(jsonPath("$.visitCode").value(nullValue()));

        // 6. He starts the route: one customer is notified "en camino".
        var route = call(post("/api/v1/technicians/me/route/start"), technician, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.started").value(true))
                .andReturn().getResponse().getContentAsString();
        List<Integer> onTheWay = JsonPath.read(route, "$.stops[?(@.onTheWay == true)].appointmentId");
        assertThat(onTheWay).hasSize(1);
        call(get("/api/v1/appointments/" + onTheWay.getFirst() + "/notifications"), contractor, null)
                .andExpect(jsonPath("$[*].kind", hasItem("ON_THE_WAY")))
                .andExpect(jsonPath("$[*].body", hasItem(containsString("código de visita"))));

        // 7. Chat with that customer: "No encuentro la casa" triggers an assistant message.
        call(post("/api/v1/technicians/me/visits/" + onTheWay.getFirst() + "/messages"), technician, "{\"text\":\"No encuentro la casa\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[1].sender").value("ASSISTANT"));

        // 8. Wrong code is rejected, right code starts the visit.
        call(post("/api/v1/technicians/me/visits/" + id + "/code-confirmations"), technician, "{\"code\":\"" + wrong(code) + "\"}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message", containsString("no coincide")));
        call(post("/api/v1/technicians/me/visits/" + id + "/code-confirmations"), technician, "{\"code\":\"" + code + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ATENDIENDO"));

        // 9. While attending, the customer can no longer reschedule.
        call(patch("/api/v1/appointments/" + id + "/reschedule"), assistant, slotJson(today.plusDays(1), "09:00", "11:00"))
                .andExpect(status().isConflict());

        // 10. Visit attended: message to the customer and indicators updated.
        call(post("/api/v1/technicians/me/visits/" + id + "/completion"), technician, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ATENDIDO"));
        call(get("/api/v1/appointments/" + id + "/notifications"), contractor, null)
                .andExpect(jsonPath("$[*].kind", hasItems("VISIT_STARTED", "VISIT_ATTENDED")));
        call(post("/api/v1/technicians/me/visits/" + id + "/messages"), technician, "{\"text\":\"Hola\"}")
                .andExpect(status().isConflict());
        call(get("/api/v1/indicators?period=DAY"), contractor, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts.attended", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.presence.goal").value(80))
                .andExpect(jsonPath("$.trend", hasSize(8)));
        call(get("/api/v1/technicians/me/indicators?period=DAY"), technician, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts.attended", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.week", hasSize(5)));
    }

    @Test
    void rescheduleReordersTheRouteAndIsLogged() throws Exception {
        int id = scheduleAndAssignToCarlos("Rocío Cambio");
        call(patch("/api/v1/appointments/" + id + "/reschedule"), assistant, slotJson(today.plusDays(1), "09:00", "11:00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REPROGRAMADO"));
        call(get("/api/v1/technicians/me/route"), technician, null)
                .andExpect(jsonPath("$.stops[*].appointmentId", not(hasItem(id))));
        call(get("/api/v1/route-changes?date=" + today), contractor, null)
                .andExpect(jsonPath("$[*].message", hasItem(containsString("Rocío Cambio reprogramó su cita"))));
        call(get("/api/v1/technicians/me/route-changes"), technician, null)
                .andExpect(jsonPath("$[*].kind", hasItem("RESCHEDULED")));
    }

    @Test
    void technicianCanMarkCustomerAbsent() throws Exception {
        int id = scheduleAndAssignToCarlos("Pablo Ausente");
        call(post("/api/v1/technicians/me/visits/" + id + "/absence"), technician, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AUSENTE"));
        call(get("/api/v1/appointments/" + id + "/notifications"), contractor, null)
                .andExpect(jsonPath("$[*].kind", hasItem("CUSTOMER_ABSENT")));
    }

    @Test
    void securityRules() throws Exception {
        mvc.perform(get("/api/v1/appointments")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/authentication/sign-in").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"marco.lara\",\"password\":\"mala\"}")).andExpect(status().isUnauthorized());
        // A technician cannot assign visits nor read the contractor panel.
        call(get("/api/v1/appointments"), technician, null).andExpect(status().isForbidden());
        call(patch("/api/v1/appointments/1/technician"), technician, "{\"technicianId\":1}").andExpect(status().isForbidden());
        // A technician cannot see another technician's visit.
        int id = scheduleAndAssignToCarlos("Visita Privada");
        call(get("/api/v1/technicians/me/visits/" + id), token("diego.salas"), null).andExpect(status().isForbidden());
        // The coordinator sees his technicians.
        call(get("/api/v1/technicians"), contractor, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(8)))
                .andExpect(jsonPath("$[*].fullName", hasItem("Carlos Ramos")));
        call(get("/api/v1/technicians/me"), technician, null)
                .andExpect(jsonPath("$.contractorName").value("Contratista Lima 1"))
                .andExpect(jsonPath("$.languages[*].label", hasItems("Español", "Quechua")));
    }

    // ----------------------------------------------------------------------------------------------------

    private int scheduleAndAssignToCarlos(String name) throws Exception {
        var created = call(post("/api/v1/appointments"), assistant, scheduleJson(name, today, "17:00", "19:00"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        int id = JsonPath.read(created, "$.id");
        var me = call(get("/api/v1/technicians/me"), technician, null).andReturn().getResponse().getContentAsString();
        int carlosId = JsonPath.read(me, "$.id");
        call(patch("/api/v1/appointments/" + id + "/technician"), contractor, "{\"technicianId\":" + carlosId + "}")
                .andExpect(status().isOk());
        return id;
    }

    private String token(String username) throws Exception {
        var body = mvc.perform(post("/api/v1/authentication/sign-in").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    private ResultActions call(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
                               String token, String json) throws Exception {
        request.header("Authorization", "Bearer " + token);
        if (json != null) request.contentType(MediaType.APPLICATION_JSON).content(json);
        return mvc.perform(request);
    }

    private static String scheduleJson(String name, LocalDate date, String start, String end) {
        return """
                {"customerName":"%s","customerPhone":"987111222","language":"ESPANOL",
                 "street":"Av. Prueba 123","reference":"Casa celeste","district":"Los Olivos","zone":"PANAMERICANA",
                 "latitude":-11.99,"longitude":-77.065,"visitDate":"%s","windowStart":"%s","windowEnd":"%s"}
                """.formatted(name, date, start, end);
    }

    private static String slotJson(LocalDate date, String start, String end) {
        return "{\"visitDate\":\"%s\",\"windowStart\":\"%s\",\"windowEnd\":\"%s\"}".formatted(date, start, end);
    }

    private static String wrong(String code) { return code.equals("1111") ? "2222" : "1111"; }
}
