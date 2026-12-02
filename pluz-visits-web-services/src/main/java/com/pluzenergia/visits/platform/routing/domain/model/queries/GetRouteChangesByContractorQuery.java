package com.pluzenergia.visits.platform.routing.domain.model.queries;

import java.time.LocalDate;

public record GetRouteChangesByContractorQuery(Long contractorId, LocalDate date) { }
