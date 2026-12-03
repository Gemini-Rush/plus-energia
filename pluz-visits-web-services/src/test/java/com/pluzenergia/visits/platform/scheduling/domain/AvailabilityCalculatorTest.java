package com.pluzenergia.visits.platform.scheduling.domain;

import com.pluzenergia.visits.platform.scheduling.domain.model.aggregates.Appointment;
import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.AvailabilitySlot;
import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.Customer;
import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.ServiceAddress;
import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.TimeWindow;
import com.pluzenergia.visits.platform.scheduling.domain.services.AvailabilityCalculator;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.GeoLocation;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Language;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Zone;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AvailabilityCalculatorTest {

    private static final LocalDate SATURDAY = LocalDate.of(2026, 12, 5);
    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 7);
    private static final LocalDateTime EARLY_MONDAY = MONDAY.atTime(8, 0);
    private static final LocalDateTime AFTER_NINE = MONDAY.atTime(10, 30);

    @Test
    void offersOnlyMondayToFridayAndTheFourBlocks() {
        var slots = AvailabilityCalculator.calculate(SATURDAY, 3, LocalDateTime.of(2026, 12, 2, 8, 0), 2, List.of());

        assertThat(slots).extracting(AvailabilitySlot::visitDate).containsOnly(MONDAY);
        assertThat(slots).extracting(AvailabilitySlot::windowStart)
                .containsExactly(LocalTime.of(9, 0), LocalTime.of(11, 0), LocalTime.of(14, 0), LocalTime.of(16, 0));
        assertThat(slots).allSatisfy(s -> {
            assertThat(s.capacity()).isEqualTo(2);
            assertThat(s.booked()).isZero();
            assertThat(s.available()).isEqualTo(2);
        });
    }

    @Test
    void overlappingAppointmentsOccupyEveryBlockTheyTouch() {
        var nineToEleven = appointment(MONDAY, 9, 11);
        var tenToTwelve = appointment(MONDAY, 10, 12);   // overlaps 9-11 and 11-13

        var slots = AvailabilityCalculator.calculate(MONDAY, 1, EARLY_MONDAY, 2, List.of(nineToEleven, tenToTwelve));

        // 9-11 is full (2 of 2), so it is not offered; 11-13 has one left.
        assertThat(slots).extracting(AvailabilitySlot::windowStart)
                .containsExactly(LocalTime.of(11, 0), LocalTime.of(14, 0), LocalTime.of(16, 0));
        assertThat(slots.getFirst().booked()).isEqualTo(1);
        assertThat(slots.getFirst().available()).isEqualTo(1);
    }

    @Test
    void cancelledAppointmentsDoNotOccupyCapacity() {
        var cancelled = appointment(MONDAY, 9, 11);
        cancelled.cancel();

        var slots = AvailabilityCalculator.calculate(MONDAY, 1, EARLY_MONDAY, 1, List.of(cancelled));

        assertThat(slots.getFirst().windowStart()).isEqualTo(LocalTime.of(9, 0));
        assertThat(slots.getFirst().booked()).isZero();
    }

    @Test
    void noTechniciansInTheZoneMeansNothingToOffer() {
        assertThat(AvailabilityCalculator.calculate(MONDAY, 1, EARLY_MONDAY, 0, List.of())).isEmpty();
    }

    @Test
    void blocksThatAlreadyStartedTodayAreSkipped() {
        var slots = AvailabilityCalculator.calculate(MONDAY, 1, AFTER_NINE, 1, List.of());

        assertThat(slots).extracting(AvailabilitySlot::windowStart)
                .containsExactly(LocalTime.of(11, 0), LocalTime.of(14, 0), LocalTime.of(16, 0));
    }

    @Test
    void pastDaysAreNotOffered() {
        var nextTuesday = LocalDateTime.of(2026, 12, 8, 8, 0);

        assertThat(AvailabilityCalculator.calculate(MONDAY, 1, nextTuesday, 1, List.of())).isEmpty();
    }

    @Test
    void daysOutOfRangeAreRejected() {
        assertThatThrownBy(() -> AvailabilityCalculator.calculate(MONDAY, 0, EARLY_MONDAY, 1, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> AvailabilityCalculator.calculate(MONDAY, AvailabilityCalculator.MAX_DAYS + 1, EARLY_MONDAY, 1, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static Appointment appointment(LocalDate date, int startHour, int endHour) {
        return Appointment.schedule("FAC-" + startHour, 10L, new Customer("Cliente Prueba", "987000111", null, Language.ESPANOL),
                new ServiceAddress("Calle 1", null, null, Zone.PANAMERICANA), new GeoLocation(-12.0, -77.0), date,
                new TimeWindow(LocalTime.of(startHour, 0), LocalTime.of(endHour, 0)));
    }
}
