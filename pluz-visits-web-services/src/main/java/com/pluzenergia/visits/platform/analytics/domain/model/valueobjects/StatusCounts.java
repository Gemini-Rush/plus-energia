package com.pluzenergia.visits.platform.analytics.domain.model.valueobjects;

public record StatusCounts(int attended, int pending, int rescheduled, int absent) {
    /** Customer presence: attended with the customer present over visits performed (attended + absent). */
    public Integer presencePercent() {
        int performed = attended + absent;
        return performed == 0 ? null : (int) Math.round(attended * 100.0 / performed);
    }
}
