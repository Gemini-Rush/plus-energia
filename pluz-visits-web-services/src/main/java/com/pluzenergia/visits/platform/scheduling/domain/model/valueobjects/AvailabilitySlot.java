package com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects;

import java.time.LocalDate;
import java.time.LocalTime;

/** Capacity of one business day and time block offered by the WhatsApp assistant. */
public record AvailabilitySlot(LocalDate visitDate, LocalTime windowStart, LocalTime windowEnd, int capacity, int booked) {

    public int available() { return capacity - booked; }
}
