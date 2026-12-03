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
import java.time.DayOfWeek;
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
                .andExpect(jsonPath("$", hasSize(9)))   // 8 of the team + Tomás Prueba (demo tests, no visits)
                .andExpect(jsonPath("$[*].fullName", hasItem("Carlos Ramos")));
        call(get("/api/v1/technicians/me"), technician, null)
                .andExpect(jsonPath("$.contractorName").value("Contratista Lima 1"))
                .andExpect(jsonPath("$.languages[*].label", hasItems("Español", "Quechua")));
    }

    // ----------------------------------------------------------------------------------------------------

    @Test
    void assistantSeesFreeBlocksAndItsOwnBookingsReduceThem() throws Exception {
        var monday = nextMonday(today.plusDays(7));
        var before = block(slots(assistant, "PANAMERICANA", monday, 1), "09:00");

        int id = createdBy(assistant, scheduleJson("Disponibilidad Prueba", monday, "09:00", "11:00"));
        var during = slots(assistant, "PANAMERICANA", monday, 1);
        assertThat(block(during, "09:00").get("booked")).isEqualTo(1);
        assertThat(block(during, "09:00").get("capacity")).isEqualTo(before.get("capacity"));
        assertThat(block(during, "11:00").get("booked")).isEqualTo(0);   // 11-13 does not overlap 9-11

        call(patch("/api/v1/appointments/" + id + "/cancellation"), assistant, null).andExpect(status().isOk());
        assertThat(block(slots(assistant, "PANAMERICANA", monday, 1), "09:00").get("booked")).isEqualTo(0);
    }

    @Test
    void availabilityIsOnlyForTheAssistantAndSkipsWeekends() throws Exception {
        var saturday = nextMonday(today.plusDays(7)).minusDays(2);
        call(get("/api/v1/assistant/availability?zone=PANAMERICANA&from=" + saturday + "&days=2"), assistant, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
        call(get("/api/v1/assistant/availability?zone=PANAMERICANA&from=" + saturday + "&days=2"), contractor, null)
                .andExpect(status().isForbidden());
    }

    @Test
    void assistantCorrectsTheAddressUntilTheVisitIsClosed() throws Exception {
        int id = scheduleAndAssignToCarlos("Dirección Equivocada");
        call(patch("/api/v1/appointments/" + id + "/address"), assistant,
                "{\"reference\":\"Portón negro\",\"latitude\":-11.98,\"longitude\":-77.06}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.address.reference").value("Portón negro"))
                .andExpect(jsonPath("$.address.latitude").value(-11.98))
                .andExpect(jsonPath("$.address.street").value("Av. Prueba 123"));
        call(patch("/api/v1/appointments/" + id + "/address"), assistant, "{\"latitude\":-11.98}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.message", containsString("juntas")));
        call(patch("/api/v1/appointments/" + id + "/address"), contractor, "{\"reference\":\"Otra\"}")
                .andExpect(status().isForbidden());
        call(patch("/api/v1/appointments/" + id + "/cancellation"), assistant, null).andExpect(status().isOk());
        call(patch("/api/v1/appointments/" + id + "/address"), assistant, "{\"reference\":\"Tarde\"}")
                .andExpect(status().isConflict());
    }

    @Test
    void assistantFindsTheOpenAppointmentsOfAPhoneNewestFirst() throws Exception {
        var phone = "900777001";
        int older = createdBy(assistant, scheduleJson("Cliente Recurrente", phone, today.plusDays(7), "09:00", "11:00"));
        int newer = createdBy(assistant, scheduleJson("Cliente Recurrente", phone, today.plusDays(8), "09:00", "11:00"));
        call(get("/api/v1/assistant/appointments?phone=" + phone), assistant, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].id").value(newer))
                .andExpect(jsonPath("$[1].id").value(older))
                .andExpect(jsonPath("$[0].visitCode", matchesPattern("\\d{4}")));

        call(patch("/api/v1/appointments/" + older + "/cancellation"), assistant, null).andExpect(status().isOk());
        call(get("/api/v1/assistant/appointments?phone=900-777-001"), assistant, null)
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(newer));
        call(get("/api/v1/assistant/appointments?phone=" + phone), contractor, null).andExpect(status().isForbidden());
    }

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
        return scheduleJson(name, "987111222", date, start, end);
    }

    private static String scheduleJson(String name, String phone, LocalDate date, String start, String end) {
        return """
                {"customerName":"%s","customerPhone":"%s","language":"ESPANOL",
                 "street":"Av. Prueba 123","reference":"Casa celeste","district":"Los Olivos","zone":"PANAMERICANA",
                 "latitude":-11.99,"longitude":-77.065,"visitDate":"%s","windowStart":"%s","windowEnd":"%s"}
                """.formatted(name, phone, date, start, end);
    }

    private List<Map<String, Object>> slots(String token, String zone, LocalDate from, int days) throws Exception {
        var body = call(get("/api/v1/assistant/availability?zone=" + zone + "&from=" + from + "&days=" + days), token, null)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$");
    }

    private static Map<String, Object> block(List<Map<String, Object>> slots, String start) {
        return slots.stream().filter(s -> String.valueOf(s.get("windowStart")).startsWith(start)).findFirst().orElseThrow();
    }

    private int createdBy(String token, String json) throws Exception {
        var body = call(post("/api/v1/appointments"), token, json).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private static LocalDate nextMonday(LocalDate from) {
        var date = from;
        while (date.getDayOfWeek() != DayOfWeek.MONDAY) date = date.plusDays(1);
        return date;
    }

    private static String slotJson(LocalDate date, String start, String end) {
        return "{\"visitDate\":\"%s\",\"windowStart\":\"%s\",\"windowEnd\":\"%s\"}".formatted(date, start, end);
    }

    private static String wrong(String code) { return code.equals("1111") ? "2222" : "1111"; }

    @Test
    void technicianReordersHisPendingVisitsAndTheOrderSticks() throws Exception {
        var before = call(get("/api/v1/technicians/me/route"), technician, null)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Integer> pending = JsonPath.read(before, "$.stops[?(@.status == 'CONFIRMADO')].appointmentId");
        assertThat(pending.size()).isGreaterThanOrEqualTo(2);
        var reversed = new java.util.ArrayList<>(pending);
        java.util.Collections.reverse(reversed);

        var after = call(put("/api/v1/technicians/me/route/order"), technician, "{\"appointmentIds\":" + reversed + "}")
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Integer> afterOrder = JsonPath.read(after, "$.stops[?(@.status == 'CONFIRMADO')].appointmentId");
        assertThat(afterOrder).containsExactlyElementsOf(reversed);

        // The order survives a new calculation of the route (any assignment or closed visit triggers one).
        var again = call(get("/api/v1/technicians/me/route"), technician, null)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Integer> againOrder = JsonPath.read(again, "$.stops[?(@.status == 'CONFIRMADO')].appointmentId");
        assertThat(againOrder).containsExactlyElementsOf(reversed);
    }

    @Test
    void technicianCannotOrderVisitsThatAreNotHisPendingOnes() throws Exception {
        call(put("/api/v1/technicians/me/route/order"), technician, "{\"appointmentIds\":[999999]}")
                .andExpect(status().is4xxClientError());
        call(put("/api/v1/technicians/me/route/order"), technician, "{\"appointmentIds\":[]}")
                .andExpect(status().isBadRequest());
        call(put("/api/v1/technicians/me/route/order"), contractor, "{\"appointmentIds\":[1]}")
                .andExpect(status().isForbidden());
    }
}
