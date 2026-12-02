package com.pluzenergia.visits.platform.scheduling.domain.model.events;

import java.time.LocalDate;

public record AppointmentRescheduledEvent(Long appointmentId, Long technicianId, LocalDate previousDate, LocalDate newDate) { }
