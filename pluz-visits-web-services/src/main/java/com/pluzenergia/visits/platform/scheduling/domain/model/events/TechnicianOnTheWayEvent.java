package com.pluzenergia.visits.platform.scheduling.domain.model.events;



public record TechnicianOnTheWayEvent(Long appointmentId, Long technicianId, int etaMinutes) { }
