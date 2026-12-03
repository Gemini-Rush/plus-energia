package com.pluzenergia.visits.platform.routing.domain.model.commands;

import java.util.List;

/** The technician puts the pending visits of today in the order he wants to follow. */
public record ReorderRouteCommand(Long technicianId, List<Long> appointmentIds) { }
