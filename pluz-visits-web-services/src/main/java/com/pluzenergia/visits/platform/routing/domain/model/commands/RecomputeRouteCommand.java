package com.pluzenergia.visits.platform.routing.domain.model.commands;

import java.time.LocalDate;

public record RecomputeRouteCommand(Long technicianId, LocalDate date) { }
