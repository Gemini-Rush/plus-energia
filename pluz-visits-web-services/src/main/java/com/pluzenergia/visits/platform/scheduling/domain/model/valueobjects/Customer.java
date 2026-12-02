package com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects;

import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Language;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

/**
 * Customer that requested the feasibility study. attendeeName is the person who will receive the
 * technician (it can differ from the account holder, e.g. a relative).
 */
@Embeddable
public record Customer(
        @Column(name = "customer_name", nullable = false, length = 120) String fullName,
        @Column(name = "customer_phone", nullable = false, length = 20) String phone,
        @Column(name = "attendee_name", length = 120) String attendeeName,
        @Enumerated(EnumType.STRING) @Column(name = "customer_language", nullable = false, length = 20) Language language) {

    public Customer {
        if (fullName == null || fullName.isBlank()) throw new IllegalArgumentException("Customer name is required");
        if (phone == null || phone.isBlank()) throw new IllegalArgumentException("Customer phone is required");
        if (language == null) language = Language.ESPANOL;
        fullName = fullName.trim();
        attendeeName = attendeeName == null || attendeeName.isBlank() ? fullName : attendeeName.trim();
    }

    /** First name used in friendly messages ("Gracias, María"). */
    public String firstName() { return attendeeName.split("\\s+")[0]; }

    /** Phone with only the last 3 digits visible. */
    public String maskedPhone() {
        var digits = phone.replaceAll("\\D", "");
        var last = digits.length() <= 3 ? digits : digits.substring(digits.length() - 3);
        return "*** *** " + last;
    }
}
