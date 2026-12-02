package com.pluzenergia.visits.platform.routing.domain.model.valueobjects;

import com.pluzenergia.visits.platform.scheduling.interfaces.acl.AppointmentSnapshot;
import com.pluzenergia.visits.platform.workforce.interfaces.acl.TechnicianSnapshot;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Read model of a technician's route for a date. Stops are sorted by route order. */
public record RouteView(TechnicianSnapshot technician, LocalDate date, Instant startedAt, List<AppointmentSnapshot> stops) {
    /** First stop that is not closed: in progress or the next one to visit. */
    public Long currentAppointmentId() {
        return stops.stream().filter(s -> !s.isClosed()).map(AppointmentSnapshot::id).findFirst().orElse(null);
    }
}
