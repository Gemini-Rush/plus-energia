package com.pluzenergia.visits.platform.scheduling.interfaces.rest.resources;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public record AppointmentResource(
        Long id, String requestNumber, String status, String statusLabel,
        CustomerResource customer, AddressResource address,
        LocalDate visitDate, LocalTime windowStart, LocalTime windowEnd,
        Long technicianId, String technicianName,
        Integer routeOrder, LocalTime estimatedArrival, Instant onTheWayAt, Instant startedAt, Instant closedAt,
        int rescheduleCount, String offeredDates,
        List<PhotoEvidenceResource> photos, String photosSummary,
        boolean canReschedule, boolean chatOpen,
        /* Only returned to the assistant: the technician must ask the customer for it. */
        String visitCode) { }
