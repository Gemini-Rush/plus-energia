package com.pluzenergia.visits.platform.scheduling.domain.model.queries;

import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.AppointmentStatus;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Language;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Zone;

import java.time.LocalDate;
import java.util.Set;

/**
 * Filters for the contractor panel. Null values mean "no filter". When from/to are null, appointments without
 * date (pending / not contacted) are included too.
 */
public record SearchAppointmentsQuery(Long contractorId, LocalDate from, LocalDate to, Set<AppointmentStatus> statuses,
                                      Zone zone, Language language, Long technicianId, Boolean assigned) { }
