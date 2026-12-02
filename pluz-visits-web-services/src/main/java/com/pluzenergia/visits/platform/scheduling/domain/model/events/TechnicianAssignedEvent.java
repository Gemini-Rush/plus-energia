package com.pluzenergia.visits.platform.scheduling.domain.model.events;

import java.time.LocalDate;

public record TechnicianAssignedEvent(Long appointmentId, Long technicianId, Long previousTechnicianId, LocalDate visitDate) { }
