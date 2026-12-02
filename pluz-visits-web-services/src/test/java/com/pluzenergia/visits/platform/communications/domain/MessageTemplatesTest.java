package com.pluzenergia.visits.platform.communications.domain;

import com.pluzenergia.visits.platform.communications.domain.services.MessageTemplates;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MessageTemplatesTest {

    @Test
    void formatsTimesLikeThePrototype() {
        assertThat(MessageTemplates.window(LocalTime.of(9, 0), LocalTime.of(11, 0))).isEqualTo("9:00 a. m. a 11:00 a. m.");
        assertThat(MessageTemplates.time(LocalTime.of(12, 0))).isEqualTo("12:00 p. m.");
        assertThat(MessageTemplates.time(LocalTime.of(14, 30))).isEqualTo("2:30 p. m.");
    }

    @Test
    void writesAssignmentMessage() {
        var text = MessageTemplates.technicianAssigned(MessageTemplates.longDate(LocalDate.of(2026, 11, 25)),
                "9:00 a. m. a 11:00 a. m.", "Carlos Ramos", MessageTemplates.languages(List.of("Español", "Quechua")));
        assertThat(text).isEqualTo("Tu visita fue asignada. Miércoles 25 de noviembre, de 9:00 a. m. a 11:00 a. m. "
                + "Te atenderá Carlos Ramos, técnico de Pluz, que habla español y quechua.");
    }

    @Test
    void onTheWayIncludesTheCode() {
        assertThat(MessageTemplates.onTheWay("Carlos Ramos", 25, "4827")).contains("25 minutos").contains("4827");
    }
}
