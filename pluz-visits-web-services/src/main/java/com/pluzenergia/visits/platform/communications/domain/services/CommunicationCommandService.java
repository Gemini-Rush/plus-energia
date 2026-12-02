package com.pluzenergia.visits.platform.communications.domain.services;

import com.pluzenergia.visits.platform.communications.domain.model.aggregates.ConversationMessage;
import com.pluzenergia.visits.platform.communications.domain.model.aggregates.CustomerNotification;
import com.pluzenergia.visits.platform.communications.domain.model.commands.NotifyCustomerCommand;
import com.pluzenergia.visits.platform.communications.domain.model.commands.RegisterCustomerReplyCommand;
import com.pluzenergia.visits.platform.communications.domain.model.commands.SendTechnicianMessageCommand;

import java.util.List;

public interface CommunicationCommandService {
    CustomerNotification handle(NotifyCustomerCommand command);
    /** Returns the messages created (technician message plus any automatic assistant message). */
    List<ConversationMessage> handle(SendTechnicianMessageCommand command);
    ConversationMessage handle(RegisterCustomerReplyCommand command);
}
