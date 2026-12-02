package com.pluzenergia.visits.platform.scheduling.domain.model.commands;

/** contractorId is the contractor of the coordinator that performs the assignment. */
public record AssignTechnicianCommand(Long appointmentId, Long technicianId, Long contractorId) { }
