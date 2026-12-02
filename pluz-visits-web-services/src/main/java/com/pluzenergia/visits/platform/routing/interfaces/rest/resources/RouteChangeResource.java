package com.pluzenergia.visits.platform.routing.interfaces.rest.resources;

import java.time.Instant;
import java.time.LocalDate;

public record RouteChangeResource(Long id, Long technicianId, LocalDate date, String kind, String message, Instant createdAt) { }
