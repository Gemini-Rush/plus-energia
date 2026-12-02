package com.pluzenergia.visits.platform.scheduling.interfaces.rest.transform;

import com.pluzenergia.visits.platform.scheduling.domain.model.aggregates.Appointment;
import com.pluzenergia.visits.platform.scheduling.interfaces.rest.resources.*;

import java.util.function.Function;

public class AppointmentResourceFromEntityAssembler {

    public static AppointmentResource toResourceFromEntity(Appointment a, Function<Long, String> technicianNames,
                                                           boolean includeVisitCode) {
        var c = a.getCustomer();
        var ad = a.getAddress();
        var photos = a.getPhotos().stream().map(p -> new PhotoEvidenceResource(p.getType().name(), p.getType().label(),
                p.getReviewStatus().name(), p.getReviewStatus().label(), p.getUrl(), p.getNote(), p.getReceivedAt())).toList();
        return new AppointmentResource(
                a.getId(), a.getRequestNumber(), a.getStatus().name(), a.getStatus().label(),
                new CustomerResource(c.fullName(), c.attendeeName(), c.maskedPhone(), c.language().name(), c.language().label()),
                new AddressResource(ad.street(), ad.reference(), ad.district(), ad.zone().name(), ad.zone().label(),
                        a.getLocation().latitude(), a.getLocation().longitude()),
                a.getVisitDate(),
                a.getWindow() == null ? null : a.getWindow().startTime(),
                a.getWindow() == null ? null : a.getWindow().endTime(),
                a.getTechnicianId(), a.getTechnicianId() == null ? null : technicianNames.apply(a.getTechnicianId()),
                a.getRouteOrder(), a.getEstimatedArrival(), a.getOnTheWayAt(), a.getStartedAt(), a.getClosedAt(),
                a.getRescheduleCount(), a.getOfferedDates(),
                photos, a.photosSummary(), a.canBeRescheduled(), a.isChatOpen(),
                includeVisitCode ? a.getVisitCode() : null);
    }
}
