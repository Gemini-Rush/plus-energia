package com.pluzenergia.visits.platform.analytics.domain;

import com.pluzenergia.visits.platform.analytics.domain.model.valueobjects.Period;
import com.pluzenergia.visits.platform.analytics.domain.model.valueobjects.VisitRecord;
import com.pluzenergia.visits.platform.analytics.domain.services.IndicatorsCalculator;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Language;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Zone;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class IndicatorsCalculatorTest {

    private static VisitRecord v(String status) {
        return new VisitRecord(LocalDate.of(2026, 11, 25), status, Zone.PANAMERICANA, Language.ESPANOL, 1L);
    }

    @Test
    void presenceIsAttendedOverAttendedPlusAbsent() {
        var counts = IndicatorsCalculator.count(List.of(v("ATENDIDO"), v("ATENDIDO"), v("ATENDIDO"), v("AUSENTE"),
                v("CONFIRMADO"), v("REPROGRAMADO"), v("CANCELADO")));
        assertThat(counts.attended()).isEqualTo(3);
        assertThat(counts.absent()).isEqualTo(1);
        assertThat(counts.pending()).isEqualTo(1);
        assertThat(counts.rescheduled()).isEqualTo(1);
        assertThat(counts.presencePercent()).isEqualTo(75);
        assertThat(IndicatorsCalculator.gapToGoal(75)).isEqualTo(5);
        assertThat(IndicatorsCalculator.gapToGoal(90)).isZero();
    }

    @Test
    void presenceIsUnknownWithoutPerformedVisits() {
        assertThat(IndicatorsCalculator.count(List.of(v("CONFIRMADO"))).presencePercent()).isNull();
    }

    @Test
    void weekGoesFromMondayToSunday() {
        var wednesday = LocalDate.of(2026, 11, 25);
        assertThat(Period.WEEK.start(wednesday)).isEqualTo(LocalDate.of(2026, 11, 23));
        assertThat(Period.WEEK.end(wednesday)).isEqualTo(LocalDate.of(2026, 11, 29));
        assertThat(Period.DAY.previous(wednesday)).isEqualTo(LocalDate.of(2026, 11, 24));
    }
}
