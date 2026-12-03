package com.pluzenergia.visits.platform.routing.interfaces.rest.resources;

import jakarta.validation.constraints.NotEmpty;

import java.util.List;

/** Pending visits in the order the technician wants to follow them. */
public record ReorderRouteResource(@NotEmpty List<Long> appointmentIds) { }
