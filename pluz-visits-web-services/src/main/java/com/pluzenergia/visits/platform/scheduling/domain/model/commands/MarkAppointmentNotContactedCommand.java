package com.pluzenergia.visits.platform.scheduling.domain.model.commands;

public record MarkAppointmentNotContactedCommand(Long appointmentId, String offeredDates) { }
