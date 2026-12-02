package com.pluzenergia.visits.platform.scheduling.domain.model.commands;

public record MarkCustomerAbsentCommand(Long appointmentId, Long technicianId) { }
