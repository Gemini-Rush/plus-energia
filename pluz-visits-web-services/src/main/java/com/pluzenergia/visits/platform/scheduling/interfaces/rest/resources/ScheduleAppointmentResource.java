package com.pluzenergia.visits.platform.scheduling.interfaces.rest.resources;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.time.LocalTime;

/** Payload sent by the WhatsApp assistant when the customer confirms a slot. */
public record ScheduleAppointmentResource(
        Long contractorId,
        @NotBlank String customerName,
        @NotBlank String customerPhone,
        String attendeeName,
        String language,
        @NotBlank String street,
        String reference,
        String district,
        @NotBlank String zone,
        @NotNull Double latitude,
        @NotNull Double longitude,
        LocalDate visitDate,
        LocalTime windowStart,
        LocalTime windowEnd) { }
