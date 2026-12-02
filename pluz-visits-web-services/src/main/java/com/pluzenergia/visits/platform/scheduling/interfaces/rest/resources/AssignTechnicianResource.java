package com.pluzenergia.visits.platform.scheduling.interfaces.rest.resources;

import jakarta.validation.constraints.NotNull;

public record AssignTechnicianResource(@NotNull Long technicianId) { }
