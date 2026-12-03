package com.pluzenergia.visits.platform.scheduling.domain.services;

import com.pluzenergia.visits.platform.scheduling.domain.model.aggregates.Appointment;
import com.pluzenergia.visits.platform.scheduling.domain.model.queries.*;
import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.AvailabilitySlot;
import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.SuggestedTechnician;

import java.util.List;
import java.util.Optional;

public interface AppointmentQueryService {
    Optional<Appointment> handle(GetAppointmentByIdQuery query);
    List<Appointment> handle(SearchAppointmentsQuery query);
    List<Appointment> handle(GetTechnicianVisitsQuery query);
    List<SuggestedTechnician> handle(GetTechnicianSuggestionsQuery query);
    List<AvailabilitySlot> handle(GetAvailabilityQuery query);
    List<Appointment> handle(GetAssistantAppointmentsQuery query);
}
