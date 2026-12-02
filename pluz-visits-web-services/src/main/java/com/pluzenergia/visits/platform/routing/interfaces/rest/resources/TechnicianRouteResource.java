package com.pluzenergia.visits.platform.routing.interfaces.rest.resources;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record TechnicianRouteResource(Long technicianId, String technicianName, String zone, String zoneLabel,
                                      List<String> languages, LocalDate date, boolean started, Instant startedAt,
                                      Double baseLatitude, Double baseLongitude, int totalStops, int closedStops,
                                      Long currentAppointmentId, List<RouteStopResource> stops) { }
