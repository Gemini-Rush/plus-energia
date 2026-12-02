package com.pluzenergia.visits.platform.scheduling.domain.model.events;

import java.time.LocalDate;

public record AppointmentCancelledEvent(Long appointmentId, Long technicianId, LocalDate visitDate) { }
