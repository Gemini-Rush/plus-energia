package com.pluzenergia.visits.platform.routing.domain.model.valueobjects;

import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.GeoLocation;

import java.time.LocalTime;

/** A visit to be placed in the route. eventTime is when it was closed or started (for CLOSED / IN_PROGRESS). */
public record RouteStopInput(Long appointmentId, GeoLocation location, LocalTime windowStart, LocalTime windowEnd,
                             StopState state, LocalTime eventTime) { }
