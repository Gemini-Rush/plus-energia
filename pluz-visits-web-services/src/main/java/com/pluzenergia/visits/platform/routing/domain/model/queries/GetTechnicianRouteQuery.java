package com.pluzenergia.visits.platform.routing.domain.model.queries;

import java.time.LocalDate;

public record GetTechnicianRouteQuery(Long technicianId, LocalDate date) { }
