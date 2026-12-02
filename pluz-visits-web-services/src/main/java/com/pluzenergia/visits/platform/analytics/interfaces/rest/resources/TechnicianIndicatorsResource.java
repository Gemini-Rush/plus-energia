package com.pluzenergia.visits.platform.analytics.interfaces.rest.resources;

import java.time.LocalDate;
import java.util.List;

public record TechnicianIndicatorsResource(String period, LocalDate from, LocalDate to, CountsResource counts,
                                           PresenceResource presence, List<DayBarResource> week) { }
