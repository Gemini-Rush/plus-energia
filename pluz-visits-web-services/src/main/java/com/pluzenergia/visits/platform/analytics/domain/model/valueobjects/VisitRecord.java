package com.pluzenergia.visits.platform.analytics.domain.model.valueobjects;

import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Language;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Zone;

import java.time.LocalDate;

/** Minimal data of an appointment needed to compute indicators. */
public record VisitRecord(LocalDate date, String status, Zone zone, Language language, Long technicianId) {
    public boolean attended() { return "ATENDIDO".equals(status); }
    public boolean absent() { return "AUSENTE".equals(status); }
    public boolean rescheduled() { return "REPROGRAMADO".equals(status); }
    public boolean pending() { return "PENDIENTE".equals(status) || "CONFIRMADO".equals(status) || "ATENDIENDO".equals(status); }
    public boolean cancelled() { return "CANCELADO".equals(status); }
    public boolean notContacted() { return "NO_CONTACTADO".equals(status); }
    public boolean performed() { return attended() || absent(); }
}
