package com.pluzenergia.visits.platform.scheduling.domain.model.events;

import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.VisitOutcome;

import java.time.LocalDate;

public record VisitClosedEvent(Long appointmentId, Long technicianId, LocalDate visitDate, VisitOutcome outcome) { }
