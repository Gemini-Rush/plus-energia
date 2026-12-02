package com.pluzenergia.visits.platform.communications.domain.model.queries;

import java.time.LocalDate;

/** By appointment when appointmentId is set; otherwise by contractor and day. */
public record GetCustomerNotificationsQuery(Long appointmentId, Long contractorId, LocalDate date) { }
