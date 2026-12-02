package com.pluzenergia.visits.platform.analytics.interfaces.rest.resources;

import java.time.LocalDate;

public record TrendPointResource(String label, LocalDate weekStart, Integer presence) { }
