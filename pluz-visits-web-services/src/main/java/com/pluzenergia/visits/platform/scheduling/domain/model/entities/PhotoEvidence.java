package com.pluzenergia.visits.platform.scheduling.domain.model.entities;

import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.PhotoReviewStatus;
import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.PhotoType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** Photo sent by the customer through WhatsApp and reviewed by the AI. Only accepted photos reach the technician. */
@Getter
@Embeddable
@NoArgsConstructor
public class PhotoEvidence {

    @Enumerated(EnumType.STRING)
    @Column(name = "photo_type", nullable = false, length = 20)
    private PhotoType type;

    @Enumerated(EnumType.STRING)
    @Column(name = "review_status", nullable = false, length = 20)
    private PhotoReviewStatus reviewStatus;

    @Column(name = "url", length = 500)
    private String url;

    @Column(name = "note", length = 200)
    private String note;

    @Column(name = "received_at")
    private Instant receivedAt;

    public PhotoEvidence(PhotoType type, PhotoReviewStatus reviewStatus, String url, String note, Instant receivedAt) {
        if (type == null || reviewStatus == null) throw new IllegalArgumentException("Photo type and review status are required");
        this.type = type;
        this.reviewStatus = reviewStatus;
        this.url = url;
        this.note = note;
        this.receivedAt = receivedAt;
    }

    public boolean isAccepted() { return reviewStatus == PhotoReviewStatus.REVISADA_IA; }
}
