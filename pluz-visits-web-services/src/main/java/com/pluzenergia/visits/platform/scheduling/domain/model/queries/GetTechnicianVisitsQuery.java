package com.pluzenergia.visits.platform.scheduling.domain.model.queries;

import java.time.LocalDate;

public record GetTechnicianVisitsQuery(Long technicianId, LocalDate from, LocalDate to) { }
