package com.pluzenergia.visits.platform.communications.domain.model.aggregates;

import com.pluzenergia.visits.platform.communications.domain.model.valueobjects.NotificationKind;
import com.pluzenergia.visits.platform.shared.domain.model.aggregates.AuditableAbstractAggregateRoot;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** A WhatsApp message sent to the customer through the official Pluz account (outbox). */
@Getter
@Entity
@Table(name = "customer_notifications")
@NoArgsConstructor
public class CustomerNotification extends AuditableAbstractAggregateRoot<CustomerNotification> {

    @Column(nullable = false)
    private Long appointmentId;

    @Column(nullable = false)
    private Long contractorId;

    @Column(nullable = false, length = 120)
    private String recipientName;

    @Column(nullable = false, length = 20)
    private String recipientPhone;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private NotificationKind kind;

    @Column(nullable = false, length = 600)
    private String body;

    @Column(nullable = false)
    private Instant sentAt;

    public CustomerNotification(Long appointmentId, Long contractorId, String recipientName, String recipientPhone,
                                NotificationKind kind, String body, Instant sentAt) {
        if (appointmentId == null || body == null || body.isBlank()) throw new IllegalArgumentException("Appointment and body are required");
        this.appointmentId = appointmentId;
        this.contractorId = contractorId;
        this.recipientName = recipientName;
        this.recipientPhone = recipientPhone;
        this.kind = kind;
        this.body = body;
        this.sentAt = sentAt;
    }
}
