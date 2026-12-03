package com.pluzenergia.visits.platform.scheduling.domain.model.queries;

/** Open (not closed) appointments of the customer phone that wrote to the assistant. */
public record GetAssistantAppointmentsQuery(String phone) { }
