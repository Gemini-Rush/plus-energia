package com.pluzenergia.visits.platform.scheduling.domain.model.commands;

import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.TimeWindow;

import java.time.LocalDate;

public record ConfirmAppointmentScheduleCommand(Long appointmentId, LocalDate visitDate, TimeWindow window) { }
