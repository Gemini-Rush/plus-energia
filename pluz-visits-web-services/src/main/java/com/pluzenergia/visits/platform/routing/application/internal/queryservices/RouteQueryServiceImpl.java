package com.pluzenergia.visits.platform.routing.application.internal.queryservices;

import com.pluzenergia.visits.platform.routing.domain.model.aggregates.RouteChange;
import com.pluzenergia.visits.platform.routing.domain.model.aggregates.TechnicianRoute;
import com.pluzenergia.visits.platform.routing.domain.model.queries.*;
import com.pluzenergia.visits.platform.routing.domain.model.valueobjects.RouteView;
import com.pluzenergia.visits.platform.routing.domain.services.RouteQueryService;
import com.pluzenergia.visits.platform.routing.infrastructure.persistence.jpa.repositories.RouteChangeRepository;
import com.pluzenergia.visits.platform.routing.infrastructure.persistence.jpa.repositories.TechnicianRouteRepository;
import com.pluzenergia.visits.platform.scheduling.interfaces.acl.AppointmentSnapshot;
import com.pluzenergia.visits.platform.scheduling.interfaces.acl.SchedulingContextFacade;
import com.pluzenergia.visits.platform.shared.domain.exceptions.ResourceNotFoundException;
import com.pluzenergia.visits.platform.workforce.interfaces.acl.WorkforceContextFacade;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class RouteQueryServiceImpl implements RouteQueryService {

    private static final Comparator<AppointmentSnapshot> BY_ROUTE_ORDER = Comparator
            .comparing(AppointmentSnapshot::routeOrder, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(AppointmentSnapshot::windowStart, Comparator.nullsLast(Comparator.naturalOrder()));

    private final TechnicianRouteRepository routeRepository;
    private final RouteChangeRepository changeRepository;
    private final SchedulingContextFacade schedulingContextFacade;
    private final WorkforceContextFacade workforceContextFacade;

    public RouteQueryServiceImpl(TechnicianRouteRepository routeRepository, RouteChangeRepository changeRepository,
                                 SchedulingContextFacade schedulingContextFacade, WorkforceContextFacade workforceContextFacade) {
        this.routeRepository = routeRepository;
        this.changeRepository = changeRepository;
        this.schedulingContextFacade = schedulingContextFacade;
        this.workforceContextFacade = workforceContextFacade;
    }

    @Override
    public RouteView handle(GetTechnicianRouteQuery q) {
        var technician = workforceContextFacade.fetchTechnician(q.technicianId())
                .orElseThrow(() -> new ResourceNotFoundException("Técnico no encontrado: " + q.technicianId()));
        var stops = schedulingContextFacade.fetchTechnicianAppointments(q.technicianId(), q.date()).stream()
                .sorted(BY_ROUTE_ORDER).toList();
        var startedAt = routeRepository.findByTechnicianIdAndRouteDate(q.technicianId(), q.date())
                .map(TechnicianRoute::getStartedAt).orElse(null);
        return new RouteView(technician, q.date(), startedAt, stops);
    }

    @Override
    public List<RouteView> handle(GetContractorRoutesQuery q) {
        return workforceContextFacade.fetchTechniciansByContractor(q.contractorId()).stream()
                .map(t -> handle(new GetTechnicianRouteQuery(t.id(), q.date())))
                .filter(r -> !r.stops().isEmpty())
                .toList();
    }

    @Override
    public List<RouteChange> handle(GetRouteChangesByContractorQuery q) {
        return changeRepository.findByContractorIdAndRouteDateOrderByCreatedAtDesc(q.contractorId(), q.date());
    }

    @Override
    public List<RouteChange> handle(GetRouteChangesByTechnicianQuery q) {
        return changeRepository.findByTechnicianIdAndRouteDateOrderByCreatedAtDesc(q.technicianId(), q.date());
    }
}
