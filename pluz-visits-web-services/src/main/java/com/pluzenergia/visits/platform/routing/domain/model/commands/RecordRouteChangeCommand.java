package com.pluzenergia.visits.platform.routing.domain.model.commands;

import com.pluzenergia.visits.platform.routing.domain.model.valueobjects.RouteChangeKind;

import java.time.LocalDate;

public record RecordRouteChangeCommand(Long contractorId, Long technicianId, LocalDate date, RouteChangeKind kind, String message) { }
