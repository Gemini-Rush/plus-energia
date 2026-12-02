package com.pluzenergia.visits.platform.analytics.interfaces.rest.resources;

import java.util.List;

public record TechnicianPerformanceResource(Long technicianId, String fullName, String initials, List<String> languages,
                                            String zoneLabel, int attended, int pending, int rescheduled, int absent,
                                            Integer presence, int visitsToday) { }
