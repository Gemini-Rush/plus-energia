package com.pluzenergia.visits.platform.scheduling.domain.model.events;

import java.time.LocalDate;

public record AppointmentScheduledEvent(Long appointmentId, Long contractorId, LocalDate visitDate) { }
