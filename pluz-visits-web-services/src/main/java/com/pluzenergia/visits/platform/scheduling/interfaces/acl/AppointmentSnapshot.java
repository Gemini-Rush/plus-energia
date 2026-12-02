package com.pluzenergia.visits.platform.scheduling.interfaces.acl;

import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.GeoLocation;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Language;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Zone;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

/** Read-only view of an appointment shared with routing, communications and analytics. */
public record AppointmentSnapshot(
        Long id, String requestNumber, Long contractorId, Long technicianId,
        String customerName, String attendeeName, String attendeeFirstName, String customerPhone, Language language,
        String street, String reference, String district, Zone zone, GeoLocation location,
        LocalDate visitDate, LocalTime windowStart, LocalTime windowEnd,
        String status, String statusLabel, String visitCode,
        Integer routeOrder, LocalTime estimatedArrival,
        Instant onTheWayAt, Instant startedAt, Instant closedAt, int rescheduleCount, String photosSummary) {

    public boolean isClosed() { return "ATENDIDO".equals(status) || "AUSENTE".equals(status) || "CANCELADO".equals(status); }
    public boolean isCancelled() { return "CANCELADO".equals(status); }
    public boolean isAttending() { return "ATENDIENDO".equals(status); }
    public boolean isWaiting() { return "CONFIRMADO".equals(status) || "REPROGRAMADO".equals(status); }
    public boolean isChatOpen() { return onTheWayAt != null && (isWaiting() || isAttending()); }
}
