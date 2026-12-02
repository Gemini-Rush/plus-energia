package com.pluzenergia.visits.platform.communications.domain.model.commands;

public record SendTechnicianMessageCommand(Long appointmentId, Long technicianId, String text) { }
