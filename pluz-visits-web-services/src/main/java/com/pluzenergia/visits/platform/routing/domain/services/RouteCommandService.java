package com.pluzenergia.visits.platform.routing.domain.services;

import com.pluzenergia.visits.platform.routing.domain.model.aggregates.RouteChange;
import com.pluzenergia.visits.platform.routing.domain.model.aggregates.TechnicianRoute;
import com.pluzenergia.visits.platform.routing.domain.model.commands.*;

public interface RouteCommandService {
    void handle(RecomputeRouteCommand command);
    TechnicianRoute handle(StartRouteCommand command);
    TechnicianRoute handle(ReorderRouteCommand command);
    void handle(AdvanceRouteAfterVisitClosedCommand command);
    RouteChange handle(RecordRouteChangeCommand command);
}
