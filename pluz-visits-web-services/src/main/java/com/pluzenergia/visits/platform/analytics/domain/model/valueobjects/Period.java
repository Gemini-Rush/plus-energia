package com.pluzenergia.visits.platform.analytics.domain.model.valueobjects;

import java.time.LocalDate;

/** DAY covers one date; WEEK covers Monday to Sunday of the date's week. */
public enum Period {
    DAY, WEEK;

    public LocalDate start(LocalDate date) {
        return this == DAY ? date : date.minusDays(date.getDayOfWeek().getValue() - 1L);
    }

    public LocalDate end(LocalDate date) {
        return this == DAY ? date : start(date).plusDays(6);
    }

    public LocalDate previous(LocalDate date) {
        return this == DAY ? date.minusDays(1) : date.minusWeeks(1);
    }
}
