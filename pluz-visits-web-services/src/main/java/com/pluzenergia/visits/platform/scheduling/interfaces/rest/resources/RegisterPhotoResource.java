package com.pluzenergia.visits.platform.scheduling.interfaces.rest.resources;

import jakarta.validation.constraints.NotBlank;

public record RegisterPhotoResource(@NotBlank String type, @NotBlank String reviewStatus, String url, String note) { }
