package com.pluzenergia.visits.platform.communications.application.internal.queryservices;

import com.pluzenergia.visits.platform.communications.domain.model.aggregates.ConversationMessage;
import com.pluzenergia.visits.platform.communications.domain.model.aggregates.CustomerNotification;
import com.pluzenergia.visits.platform.communications.domain.model.queries.GetConversationQuery;
import com.pluzenergia.visits.platform.communications.domain.model.queries.GetCustomerNotificationsQuery;
import com.pluzenergia.visits.platform.communications.domain.services.CommunicationQueryService;
import com.pluzenergia.visits.platform.communications.infrastructure.persistence.jpa.repositories.ConversationMessageRepository;
import com.pluzenergia.visits.platform.communications.infrastructure.persistence.jpa.repositories.CustomerNotificationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class CommunicationQueryServiceImpl implements CommunicationQueryService {
    private final ConversationMessageRepository messageRepository;
    private final CustomerNotificationRepository notificationRepository;
    private final Clock clock;

    public CommunicationQueryServiceImpl(ConversationMessageRepository messageRepository,
                                         CustomerNotificationRepository notificationRepository, Clock clock) {
        this.messageRepository = messageRepository;
        this.notificationRepository = notificationRepository;
        this.clock = clock;
    }

    @Override
    public List<ConversationMessage> handle(GetConversationQuery query) {
        return messageRepository.findByAppointmentIdOrderBySentAtAscIdAsc(query.appointmentId());
    }

    @Override
    public List<CustomerNotification> handle(GetCustomerNotificationsQuery query) {
        if (query.appointmentId() != null) return notificationRepository.findByAppointmentIdOrderBySentAtAsc(query.appointmentId());
        var zone = clock.getZone();
        var from = query.date().atStartOfDay(zone).toInstant();
        var to = query.date().plusDays(1).atStartOfDay(zone).toInstant();
        return notificationRepository.findByContractorIdAndSentAtBetweenOrderBySentAtDesc(query.contractorId(), from, to);
    }
}
