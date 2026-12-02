package com.pluzenergia.visits.platform.routing.domain.model.queries;

import java.time.LocalDate;

public record GetRouteChangesByTechnicianQuery(Long technicianId, LocalDate date) { }
