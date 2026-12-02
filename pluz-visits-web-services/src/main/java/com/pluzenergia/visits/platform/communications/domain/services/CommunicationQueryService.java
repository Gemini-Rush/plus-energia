package com.pluzenergia.visits.platform.communications.domain.services;

import com.pluzenergia.visits.platform.communications.domain.model.aggregates.ConversationMessage;
import com.pluzenergia.visits.platform.communications.domain.model.aggregates.CustomerNotification;
import com.pluzenergia.visits.platform.communications.domain.model.queries.GetConversationQuery;
import com.pluzenergia.visits.platform.communications.domain.model.queries.GetCustomerNotificationsQuery;

import java.util.List;

public interface CommunicationQueryService {
    List<ConversationMessage> handle(GetConversationQuery query);
    List<CustomerNotification> handle(GetCustomerNotificationsQuery query);
}
