package com.pluzenergia.visits.platform.routing.domain.model.valueobjects;

import java.time.LocalTime;

/** Result of planning: position in the route and estimated arrival (null for visits already closed). */
public record PlannedStop(Long appointmentId, int order, LocalTime estimatedArrival) { }
