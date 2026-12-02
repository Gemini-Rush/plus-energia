package com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.time.LocalTime;

/** Two-hour arrival window offered to the customer (e.g. 9:00 to 11:00). */
@Embeddable
public record TimeWindow(
        @Column(name = "window_start") LocalTime startTime,
        @Column(name = "window_end") LocalTime endTime) {

    public TimeWindow {
        if (startTime == null || endTime == null) throw new IllegalArgumentException("Time window is required");
        if (!endTime.isAfter(startTime)) throw new IllegalArgumentException("Window end must be after its start");
    }
}
