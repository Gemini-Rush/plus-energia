package com.pluzenergia.visits.platform.routing.domain.services;

import com.pluzenergia.visits.platform.routing.domain.model.aggregates.RouteChange;
import com.pluzenergia.visits.platform.routing.domain.model.queries.*;
import com.pluzenergia.visits.platform.routing.domain.model.valueobjects.RouteView;

import java.util.List;

public interface RouteQueryService {
    RouteView handle(GetTechnicianRouteQuery query);
    List<RouteView> handle(GetContractorRoutesQuery query);
    List<RouteChange> handle(GetRouteChangesByContractorQuery query);
    List<RouteChange> handle(GetRouteChangesByTechnicianQuery query);
}
