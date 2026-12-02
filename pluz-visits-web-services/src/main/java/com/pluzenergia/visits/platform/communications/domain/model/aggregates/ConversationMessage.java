package com.pluzenergia.visits.platform.communications.domain.model.aggregates;

import com.pluzenergia.visits.platform.communications.domain.model.valueobjects.MessageSender;
import com.pluzenergia.visits.platform.shared.domain.model.aggregates.AuditableAbstractAggregateRoot;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** Message of the chat between technician and customer. The customer never sees the technician's number. */
@Getter
@Entity
@Table(name = "conversation_messages")
@NoArgsConstructor
public class ConversationMessage extends AuditableAbstractAggregateRoot<ConversationMessage> {

    @Column(nullable = false)
    private Long appointmentId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MessageSender sender;

    @Column(nullable = false, length = 500)
    private String body;

    @Column(nullable = false)
    private Instant sentAt;

    public ConversationMessage(Long appointmentId, MessageSender sender, String body, Instant sentAt) {
        if (appointmentId == null || sender == null) throw new IllegalArgumentException("Appointment and sender are required");
        if (body == null || body.isBlank()) throw new IllegalArgumentException("El mensaje no puede estar vacío");
        if (body.length() > 500) throw new IllegalArgumentException("El mensaje es muy largo");
        this.appointmentId = appointmentId;
        this.sender = sender;
        this.body = body.trim();
        this.sentAt = sentAt;
    }
}
