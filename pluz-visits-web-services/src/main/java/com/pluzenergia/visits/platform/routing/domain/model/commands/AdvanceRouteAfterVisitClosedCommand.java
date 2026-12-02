package com.pluzenergia.visits.platform.routing.domain.model.commands;

import java.time.LocalDate;

public record AdvanceRouteAfterVisitClosedCommand(Long technicianId, LocalDate date) { }
