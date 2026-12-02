package com.pluzenergia.visits.platform.scheduling.interfaces.rest.resources;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.LocalTime;

public record ScheduleSlotResource(@NotNull LocalDate visitDate, @NotNull LocalTime windowStart, @NotNull LocalTime windowEnd) { }
