package com.pluzenergia.visits.platform.communications.infrastructure.persistence.jpa.repositories;

import com.pluzenergia.visits.platform.communications.domain.model.aggregates.CustomerNotification;
import com.pluzenergia.visits.platform.communications.domain.model.valueobjects.NotificationKind;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface CustomerNotificationRepository extends JpaRepository<CustomerNotification, Long> {
    List<CustomerNotification> findByAppointmentIdOrderBySentAtAsc(Long appointmentId);
    List<CustomerNotification> findByContractorIdAndSentAtBetweenOrderBySentAtDesc(Long contractorId, Instant from, Instant to);
    List<CustomerNotification> findByAppointmentIdAndKind(Long appointmentId, NotificationKind kind);
}
