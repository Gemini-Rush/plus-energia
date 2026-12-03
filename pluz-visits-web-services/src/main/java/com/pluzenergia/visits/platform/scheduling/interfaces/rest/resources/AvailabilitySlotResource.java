package com.pluzenergia.visits.platform.scheduling.interfaces.rest.resources;

import java.time.LocalDate;
import java.time.LocalTime;

public record AvailabilitySlotResource(LocalDate visitDate, LocalTime windowStart, LocalTime windowEnd,
                                       int capacity, int booked, int available) { }
