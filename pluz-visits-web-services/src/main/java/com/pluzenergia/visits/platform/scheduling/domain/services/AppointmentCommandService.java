package com.pluzenergia.visits.platform.scheduling.domain.services;

import com.pluzenergia.visits.platform.scheduling.domain.model.aggregates.Appointment;
import com.pluzenergia.visits.platform.scheduling.domain.model.commands.*;

public interface AppointmentCommandService {
    Appointment handle(ScheduleAppointmentCommand command);
    Appointment handle(ConfirmAppointmentScheduleCommand command);
    Appointment handle(MarkAppointmentNotContactedCommand command);
    Appointment handle(AssignTechnicianCommand command);
    Appointment handle(RescheduleAppointmentCommand command);
    Appointment handle(CancelAppointmentCommand command);
    Appointment handle(RegisterPhotoEvidenceCommand command);
    Appointment handle(ConfirmVisitCodeCommand command);
    Appointment handle(CompleteVisitCommand command);
    Appointment handle(MarkCustomerAbsentCommand command);
    Appointment handle(UpdateAppointmentAddressCommand command);
}
