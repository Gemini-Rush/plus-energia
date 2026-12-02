package com.pluzenergia.visits.platform.scheduling.domain.model.commands;

import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.Customer;
import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.ServiceAddress;
import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.TimeWindow;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.GeoLocation;

import java.time.LocalDate;

/** Sent by the WhatsApp assistant when the customer confirms a slot (or leaves it pending). */
public record ScheduleAppointmentCommand(Long contractorId, Customer customer, ServiceAddress address,
                                         GeoLocation location, LocalDate visitDate, TimeWindow window) { }
