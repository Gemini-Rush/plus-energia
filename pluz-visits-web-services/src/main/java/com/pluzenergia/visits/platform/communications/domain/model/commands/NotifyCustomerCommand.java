package com.pluzenergia.visits.platform.communications.domain.model.commands;

import com.pluzenergia.visits.platform.communications.domain.model.valueobjects.NotificationKind;

public record NotifyCustomerCommand(Long appointmentId, NotificationKind kind, String body) { }
