package com.pluzenergia.visits.platform.communications.infrastructure.persistence.jpa.repositories;

import com.pluzenergia.visits.platform.communications.domain.model.aggregates.ConversationMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ConversationMessageRepository extends JpaRepository<ConversationMessage, Long> {
    List<ConversationMessage> findByAppointmentIdOrderBySentAtAscIdAsc(Long appointmentId);
}
