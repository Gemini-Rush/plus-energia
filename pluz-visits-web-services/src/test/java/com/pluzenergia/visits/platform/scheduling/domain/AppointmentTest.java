package com.pluzenergia.visits.platform.scheduling.domain;

import com.pluzenergia.visits.platform.scheduling.domain.model.aggregates.Appointment;
import com.pluzenergia.visits.platform.scheduling.domain.model.events.TechnicianAssignedEvent;
import com.pluzenergia.visits.platform.scheduling.domain.model.events.VisitClosedEvent;
import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.*;
import com.pluzenergia.visits.platform.shared.domain.exceptions.BusinessRuleViolationException;
import com.pluzenergia.visits.platform.shared.domain.exceptions.ForbiddenOperationException;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.GeoLocation;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Language;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Zone;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.*;

class AppointmentTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 25);
    private static final Instant NOW = Instant.parse("2026-11-25T14:00:00Z");
    private static final Long CARLOS = 1L;
    private static final Long DIEGO = 2L;

    private Appointment appointment;

    @BeforeEach
    void setUp() {
        appointment = Appointment.schedule("FAC-1", 10L,
                new Customer("María Quispe", "987654321", null, Language.ESPANOL),
                new ServiceAddress("Av. Los Pinos 214", "Frente a la bodega verde", "Independencia", Zone.PANAMERICANA),
                new GeoLocation(-11.99, -77.05), TODAY, new TimeWindow(LocalTime.of(9, 0), LocalTime.of(11, 0)));
        ReflectionTestUtils.setField(appointment, "id", 100L);
        appointment.overrideVisitCode("4827");
    }

    @Test
    void scheduleWithDateIsConfirmedAndWithoutDateIsPending() {
        assertThat(appointment.getStatus()).isEqualTo(AppointmentStatus.CONFIRMADO);
        var pending = Appointment.schedule("FAC-2", 10L, new Customer("Ana", "999", null, null),
                new ServiceAddress("Calle 1", null, null, Zone.COLONIAL), new GeoLocation(-12.0, -77.0), null, null);
        assertThat(pending.getStatus()).isEqualTo(AppointmentStatus.PENDIENTE);
        assertThat(pending.getCustomer().language()).isEqualTo(Language.ESPANOL);
    }

    @Test
    void customerPhoneIsMasked() {
        assertThat(appointment.getCustomer().maskedPhone()).isEqualTo("*** *** 321");
        assertThat(appointment.getCustomer().firstName()).isEqualTo("María");
    }

    @Test
    void assigningATechnicianRegistersEvent() {
        appointment.assignTechnician(CARLOS, NOW);
        assertThat(appointment.getTechnicianId()).isEqualTo(CARLOS);
        assertThat(appointment.domainEventsForTest()).anyMatch(e -> e instanceof TechnicianAssignedEvent t && t.technicianId().equals(CARLOS));
    }

    @Test
    void cannotAssignAPendingAppointment() {
        var pending = Appointment.schedule("FAC-3", 10L, new Customer("Ana", "999", null, null),
                new ServiceAddress("Calle 1", null, null, Zone.COLONIAL), new GeoLocation(-12.0, -77.0), null, null);
        assertThatThrownBy(() -> pending.assignTechnician(CARLOS, NOW)).isInstanceOf(BusinessRuleViolationException.class);
    }

    @Test
    void wrongCodeIsRejectedAndRightCodeStartsTheVisit() {
        appointment.assignTechnician(CARLOS, NOW);
        assertThatThrownBy(() -> appointment.confirmVisitCode(CARLOS, "1111", TODAY, NOW))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("no coincide");
        appointment.confirmVisitCode(CARLOS, "4827", TODAY, NOW);
        assertThat(appointment.getStatus()).isEqualTo(AppointmentStatus.ATENDIENDO);
        assertThat(appointment.isChatOpen()).isTrue();
    }

    @Test
    void onlyTheAssignedTechnicianActsOnTheVisit() {
        appointment.assignTechnician(CARLOS, NOW);
        assertThatThrownBy(() -> appointment.confirmVisitCode(DIEGO, "4827", TODAY, NOW))
                .isInstanceOf(ForbiddenOperationException.class);
    }

    @Test
    void codeOnlyWorksOnTheVisitDay() {
        appointment.assignTechnician(CARLOS, NOW);
        assertThatThrownBy(() -> appointment.confirmVisitCode(CARLOS, "4827", TODAY.minusDays(1), NOW))
                .isInstanceOf(BusinessRuleViolationException.class);
    }

    @Test
    void cannotRescheduleOnceTheVisitStarted() {
        appointment.assignTechnician(CARLOS, NOW);
        appointment.confirmVisitCode(CARLOS, "4827", TODAY, NOW);
        assertThatThrownBy(() -> appointment.reschedule(TODAY.plusDays(1), new TimeWindow(LocalTime.of(9, 0), LocalTime.of(11, 0))))
                .isInstanceOf(BusinessRuleViolationException.class).hasMessageContaining("no se puede reprogramar");
    }

    @Test
    void rescheduleChangesStatusAndClearsRoutePosition() {
        appointment.assignTechnician(CARLOS, NOW);
        appointment.updateRoutePosition(2, LocalTime.of(10, 20));
        appointment.reschedule(TODAY.plusDays(2), new TimeWindow(LocalTime.of(14, 0), LocalTime.of(16, 0)));
        assertThat(appointment.getStatus()).isEqualTo(AppointmentStatus.REPROGRAMADO);
        assertThat(appointment.getRescheduleCount()).isEqualTo(1);
        assertThat(appointment.getRouteOrder()).isNull();
        assertThat(appointment.canBeRescheduled()).isTrue();
    }

    @Test
    void completeRequiresTheCodeFirst() {
        appointment.assignTechnician(CARLOS, NOW);
        assertThatThrownBy(() -> appointment.complete(CARLOS, NOW)).isInstanceOf(BusinessRuleViolationException.class);
        appointment.confirmVisitCode(CARLOS, "4827", TODAY, NOW);
        appointment.complete(CARLOS, NOW);
        assertThat(appointment.getStatus()).isEqualTo(AppointmentStatus.ATENDIDO);
        assertThat(appointment.isChatOpen()).isFalse();
        assertThat(appointment.domainEventsForTest()).anyMatch(e -> e instanceof VisitClosedEvent c && c.outcome() == VisitOutcome.ATTENDED);
    }

    @Test
    void customerAbsentClosesTheVisit() {
        appointment.assignTechnician(CARLOS, NOW);
        appointment.markCustomerAbsent(CARLOS, TODAY, NOW);
        assertThat(appointment.getStatus()).isEqualTo(AppointmentStatus.AUSENTE);
        assertThatThrownBy(() -> appointment.cancel()).isInstanceOf(BusinessRuleViolationException.class);
    }

    @Test
    void photosSummaryTellsTheTechnicianWhatIsMissing() {
        assertThat(appointment.photosSummary()).isEqualTo("Falta la foto de la fachada");
        appointment.registerPhoto(new com.pluzenergia.visits.platform.scheduling.domain.model.entities.PhotoEvidence(
                PhotoType.MEDIDOR, PhotoReviewStatus.REVISADA_IA, null, null, NOW));
        assertThat(appointment.photosSummary()).isEqualTo("Falta la foto de la fachada");
        appointment.registerPhoto(new com.pluzenergia.visits.platform.scheduling.domain.model.entities.PhotoEvidence(
                PhotoType.FACHADA, PhotoReviewStatus.RECHAZADA_IA, null, "Fachada borrosa", NOW));
        assertThat(appointment.photosSummary()).isEqualTo("Falta la foto de la fachada");
        appointment.registerPhoto(new com.pluzenergia.visits.platform.scheduling.domain.model.entities.PhotoEvidence(
                PhotoType.FACHADA, PhotoReviewStatus.REVISADA_IA, null, null, NOW));
        assertThat(appointment.photosSummary()).isEqualTo("Fotos listas");
    }

    @Test
    void assistantCorrectsReferenceAndLocationButKeepsTheStreet() {
        appointment.updateAddressDetails("Portón negro, al lado de la bodega", -11.98, -77.06);
        assertThat(appointment.getAddress().reference()).isEqualTo("Portón negro, al lado de la bodega");
        assertThat(appointment.getLocation().latitude()).isEqualTo(-11.98);
        assertThat(appointment.getLocation().longitude()).isEqualTo(-77.06);
        assertThat(appointment.getAddress().street()).isEqualTo("Av. Los Pinos 214");
    }

    @Test
    void correctionNeedsLatitudeAndLongitudeTogetherAndSomethingToChange() {
        assertThatThrownBy(() -> appointment.updateAddressDetails(null, -11.98, null))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("juntas");
        assertThatThrownBy(() -> appointment.updateAddressDetails(null, null, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void addressCannotBeCorrectedOnceTheAppointmentIsClosed() {
        appointment.cancel();
        assertThatThrownBy(() -> appointment.updateAddressDetails("Otra referencia", null, null))
                .isInstanceOf(BusinessRuleViolationException.class);
    }
}
