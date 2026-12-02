package com.pluzenergia.visits.platform.scheduling.interfaces.acl;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Anti-corruption layer exposed by Scheduling to routing, communications and analytics. */
public interface SchedulingContextFacade {
    Optional<AppointmentSnapshot> fetchAppointment(Long appointmentId);

    /** Non cancelled appointments of a technician for a date. */
    List<AppointmentSnapshot> fetchTechnicianAppointments(Long technicianId, LocalDate date);

    List<AppointmentSnapshot> fetchContractorAppointments(Long contractorId, LocalDate from, LocalDate to);

    /** All appointments of a contractor, including those without date (pending, not contacted). */
    List<AppointmentSnapshot> fetchAllContractorAppointments(Long contractorId);

    void updateRoutePositions(List<RoutePosition> positions);

    void notifyTechnicianOnTheWay(Long appointmentId, int etaMinutes);

    void delayArrival(Long appointmentId, int minutes);
}
