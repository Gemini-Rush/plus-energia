package com.pluzenergia.visits.platform.analytics.domain.services;

import com.pluzenergia.visits.platform.analytics.domain.model.valueobjects.StatusCounts;
import com.pluzenergia.visits.platform.analytics.domain.model.valueobjects.VisitRecord;

import java.time.LocalDate;
import java.util.Collection;
import java.util.function.Predicate;

/** Pure functions to compute the visit indicators. */
public final class IndicatorsCalculator {

    /** Baseline presence before the solution and goal agreed with Pluz. */
    public static final int BASELINE_PRESENCE = 10;
    public static final int GOAL_PRESENCE = 80;

    private IndicatorsCalculator() { }

    public static StatusCounts count(Collection<VisitRecord> visits) {
        int attended = 0, pending = 0, rescheduled = 0, absent = 0;
        for (var v : visits) {
            if (v.attended()) attended++;
            else if (v.absent()) absent++;
            else if (v.rescheduled()) rescheduled++;
            else if (v.pending()) pending++;
        }
        return new StatusCounts(attended, pending, rescheduled, absent);
    }

    public static StatusCounts count(Collection<VisitRecord> visits, LocalDate from, LocalDate to) {
        return count(visits.stream().filter(inRange(from, to)).toList());
    }

    public static Predicate<VisitRecord> inRange(LocalDate from, LocalDate to) {
        return v -> v.date() != null && !v.date().isBefore(from) && !v.date().isAfter(to);
    }

    /** Points still needed to reach the goal (0 when reached). */
    public static int gapToGoal(Integer presence) {
        if (presence == null) return GOAL_PRESENCE;
        return Math.max(0, GOAL_PRESENCE - presence);
    }
}
