package com.pluzenergia.visits.platform.analytics.domain.model.queries;

import com.pluzenergia.visits.platform.analytics.domain.model.valueobjects.Period;

import java.time.LocalDate;

public record GetTechnicianIndicatorsQuery(Long technicianId, Long contractorId, Period period, LocalDate date) { }
