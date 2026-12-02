package com.pluzenergia.visits.platform.routing.interfaces.rest.resources;

import java.time.LocalTime;

public record RouteStopResource(Integer order, Long appointmentId, String customerName, String attendeeName,
                                String street, String reference, String district, Double latitude, Double longitude,
                                String language, String languageLabel, LocalTime windowStart, LocalTime windowEnd,
                                LocalTime estimatedArrival, String status, String statusLabel, boolean onTheWay,
                                boolean current, String photosSummary) { }
