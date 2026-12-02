package com.pluzenergia.visits.platform.analytics.interfaces.rest.resources;

import java.time.LocalDate;

public record DayBarResource(LocalDate date, String dayLabel, boolean today, int attended, int absent, int others, int total) { }
