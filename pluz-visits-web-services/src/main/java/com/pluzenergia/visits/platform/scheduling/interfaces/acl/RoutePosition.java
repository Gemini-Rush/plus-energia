package com.pluzenergia.visits.platform.scheduling.interfaces.acl;

import java.time.LocalTime;

public record RoutePosition(Long appointmentId, Integer order, LocalTime estimatedArrival) { }
