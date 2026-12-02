package com.pluzenergia.visits.platform.scheduling.interfaces.rest.resources;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record ConfirmVisitCodeResource(@NotBlank @Pattern(regexp = "\\d{4}", message = "debe tener 4 dígitos") String code) { }
