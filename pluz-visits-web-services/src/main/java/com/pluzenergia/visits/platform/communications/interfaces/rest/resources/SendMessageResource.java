package com.pluzenergia.visits.platform.communications.interfaces.rest.resources;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SendMessageResource(@NotBlank @Size(max = 500) String text) { }
