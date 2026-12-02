package com.pluzenergia.visits.platform.routing.interfaces.rest.transform;

import com.pluzenergia.visits.platform.routing.domain.model.aggregates.RouteChange;
import com.pluzenergia.visits.platform.routing.domain.model.valueobjects.RouteView;
import com.pluzenergia.visits.platform.routing.interfaces.rest.resources.RouteChangeResource;
import com.pluzenergia.visits.platform.routing.interfaces.rest.resources.RouteStopResource;
import com.pluzenergia.visits.platform.routing.interfaces.rest.resources.TechnicianRouteResource;

import java.util.Comparator;
import java.util.Objects;

public class RouteResourceAssembler {

    public static TechnicianRouteResource toResource(RouteView route) {
        var t = route.technician();
        var currentId = route.currentAppointmentId();
        var stops = route.stops().stream().map(s -> new RouteStopResource(s.routeOrder(), s.id(), s.customerName(),
                s.attendeeName(), s.street(), s.reference(), s.district(), s.location().latitude(), s.location().longitude(),
                s.language().name(), s.language().label(), s.windowStart(), s.windowEnd(), s.estimatedArrival(),
                s.status(), s.statusLabel(), s.onTheWayAt() != null && !s.isClosed(), Objects.equals(s.id(), currentId),
                s.photosSummary())).toList();
        var languages = t.languages().stream().sorted(Comparator.comparingInt(Enum::ordinal)).map(l -> l.label()).toList();
        int closed = (int) route.stops().stream().filter(s -> s.isClosed()).count();
        return new TechnicianRouteResource(t.id(), t.fullName(), t.zone().name(), t.zone().label(), languages, route.date(),
                route.startedAt() != null, route.startedAt(), t.base().latitude(), t.base().longitude(),
                stops.size(), closed, currentId, stops);
    }

    public static RouteChangeResource toResource(RouteChange c) {
        return new RouteChangeResource(c.getId(), c.getTechnicianId(), c.getRouteDate(), c.getKind().name(), c.getMessage(),
                c.getCreatedAt());
    }
}
