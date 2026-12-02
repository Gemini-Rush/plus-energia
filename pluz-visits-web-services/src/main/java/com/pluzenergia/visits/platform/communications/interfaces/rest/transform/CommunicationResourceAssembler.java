package com.pluzenergia.visits.platform.communications.interfaces.rest.transform;

import com.pluzenergia.visits.platform.communications.domain.model.aggregates.ConversationMessage;
import com.pluzenergia.visits.platform.communications.domain.model.aggregates.CustomerNotification;
import com.pluzenergia.visits.platform.communications.interfaces.rest.resources.ConversationMessageResource;
import com.pluzenergia.visits.platform.communications.interfaces.rest.resources.CustomerNotificationResource;

public class CommunicationResourceAssembler {
    public static ConversationMessageResource toResource(ConversationMessage m) {
        return new ConversationMessageResource(m.getId(), m.getAppointmentId(), m.getSender().name(), m.getBody(), m.getSentAt());
    }

    public static CustomerNotificationResource toResource(CustomerNotification n) {
        return new CustomerNotificationResource(n.getId(), n.getAppointmentId(), n.getRecipientName(), n.getKind().name(),
                n.getKind().label(), n.getBody(), n.getSentAt());
    }
}
