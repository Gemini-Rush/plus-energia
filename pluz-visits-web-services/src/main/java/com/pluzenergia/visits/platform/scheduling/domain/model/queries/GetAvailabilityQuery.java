package com.pluzenergia.visits.platform.scheduling.domain.model.queries;

import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Zone;

import java.time.LocalDate;

/** Free blocks for a zone. Null {@code from} means today; null {@code days} means the default. */
public record GetAvailabilityQuery(Zone zone, LocalDate from, Integer days) { }
