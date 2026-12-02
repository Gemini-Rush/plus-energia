package com.pluzenergia.visits.platform.scheduling.domain.model.commands;

public record ConfirmVisitCodeCommand(Long appointmentId, Long technicianId, String code) { }
