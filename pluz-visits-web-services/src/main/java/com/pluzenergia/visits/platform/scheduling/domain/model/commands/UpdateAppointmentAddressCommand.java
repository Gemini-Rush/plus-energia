package com.pluzenergia.visits.platform.scheduling.domain.model.commands;

public record UpdateAppointmentAddressCommand(Long appointmentId, String reference, Double latitude, Double longitude) { }
