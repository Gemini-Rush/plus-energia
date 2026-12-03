package com.pluzenergia.visits.platform.routing.application.internal.commandservices;

import com.pluzenergia.visits.platform.routing.domain.model.aggregates.RouteChange;
import com.pluzenergia.visits.platform.routing.domain.model.aggregates.TechnicianRoute;
import com.pluzenergia.visits.platform.routing.domain.model.commands.*;
import com.pluzenergia.visits.platform.routing.domain.model.valueobjects.PlannedStop;
import com.pluzenergia.visits.platform.routing.domain.model.valueobjects.RouteStopInput;
import com.pluzenergia.visits.platform.routing.domain.model.valueobjects.StopState;
import com.pluzenergia.visits.platform.routing.domain.services.RouteCommandService;
import com.pluzenergia.visits.platform.routing.domain.services.RoutePlanner;
import com.pluzenergia.visits.platform.routing.infrastructure.persistence.jpa.repositories.RouteChangeRepository;
import com.pluzenergia.visits.platform.routing.infrastructure.persistence.jpa.repositories.TechnicianRouteRepository;
import com.pluzenergia.visits.platform.scheduling.interfaces.acl.AppointmentSnapshot;
import com.pluzenergia.visits.platform.scheduling.interfaces.acl.RoutePosition;
import com.pluzenergia.visits.platform.scheduling.interfaces.acl.SchedulingContextFacade;
import com.pluzenergia.visits.platform.shared.domain.exceptions.BusinessRuleViolationException;
import com.pluzenergia.visits.platform.shared.domain.exceptions.ResourceNotFoundException;
import com.pluzenergia.visits.platform.workforce.interfaces.acl.WorkforceContextFacade;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;

@Service
@Transactional
public class RouteCommandServiceImpl implements RouteCommandService {

    /** Routes start at 8:00 a. m. (customers receive the day notice at that time). */
    private static final LocalTime WORKDAY_START = LocalTime.of(8, 0);

    private final TechnicianRouteRepository routeRepository;
    private final RouteChangeRepository changeRepository;
    private final SchedulingContextFacade schedulingContextFacade;
    private final WorkforceContextFacade workforceContextFacade;
    private final Clock clock;
    private final RoutePlanner planner = new RoutePlanner();

    public RouteCommandServiceImpl(TechnicianRouteRepository routeRepository, RouteChangeRepository changeRepository,
                                   SchedulingContextFacade schedulingContextFacade,
                                   WorkforceContextFacade workforceContextFacade, Clock clock) {
        this.routeRepository = routeRepository;
        this.changeRepository = changeRepository;
        this.schedulingContextFacade = schedulingContextFacade;
        this.workforceContextFacade = workforceContextFacade;
        this.clock = clock;
    }

    @Override
    public void handle(RecomputeRouteCommand command) {
        if (command.technicianId() == null || command.date() == null) return;
        var technician = workforceContextFacade.fetchTechnician(command.technicianId())
                .orElseThrow(() -> new ResourceNotFoundException("Técnico no encontrado: " + command.technicianId()));
        var appointments = schedulingContextFacade.fetchTechnicianAppointments(command.technicianId(), command.date());
        var inputs = appointments.stream().map(this::toInput).toList();
        var preferred = routeRepository.findByTechnicianIdAndRouteDate(command.technicianId(), command.date())
                .map(TechnicianRoute::getManualOrder).orElse(List.of());
        var planned = planner.plan(technician.base(), departureFor(command.date()), inputs, preferred);
        schedulingContextFacade.updateRoutePositions(planned.stream()
                .map(p -> new RoutePosition(p.appointmentId(), p.order(), p.estimatedArrival())).toList());
    }

    @Override
    public TechnicianRoute handle(StartRouteCommand command) {
        var today = LocalDate.now(clock);
        var route = routeRepository.findByTechnicianIdAndRouteDate(command.technicianId(), today)
                .orElseGet(() -> new TechnicianRoute(command.technicianId(), today));
        var pending = schedulingContextFacade.fetchTechnicianAppointments(command.technicianId(), today).stream()
                .filter(a -> !a.isClosed()).count();
        if (!route.isStarted() && pending == 0)
            throw new BusinessRuleViolationException("No tienes visitas pendientes hoy");
        boolean startedNow = route.start(clock.instant());
        route = routeRepository.save(route);
        if (startedNow) {
            handle(new RecomputeRouteCommand(command.technicianId(), today));
            notifyNextStop(command.technicianId(), today);
        }
        return route;
    }

    @Override
    public TechnicianRoute handle(ReorderRouteCommand command) {
        var today = LocalDate.now(clock);
        var ids = command.appointmentIds();
        if (ids == null || ids.isEmpty()) throw new BusinessRuleViolationException("Indica las visitas en el orden que quieres");
        if (ids.size() != new java.util.HashSet<>(ids).size()) throw new BusinessRuleViolationException("Hay visitas repetidas en el orden");
        var waiting = schedulingContextFacade.fetchTechnicianAppointments(command.technicianId(), today).stream()
                .filter(AppointmentSnapshot::isWaiting).map(AppointmentSnapshot::id).collect(java.util.stream.Collectors.toSet());
        if (!waiting.containsAll(ids))
            throw new BusinessRuleViolationException("Solo puedes ordenar visitas pendientes de tu ruta de hoy");
        var route = routeRepository.findByTechnicianIdAndRouteDate(command.technicianId(), today)
                .orElseGet(() -> new TechnicianRoute(command.technicianId(), today));
        route.chooseOrder(ids);
        route = routeRepository.save(route);
        handle(new RecomputeRouteCommand(command.technicianId(), today));
        if (route.isStarted()) notifyNextStop(command.technicianId(), today);
        return route;
    }

    @Override
    public void handle(AdvanceRouteAfterVisitClosedCommand command) {
        handle(new RecomputeRouteCommand(command.technicianId(), command.date()));
        var started = routeRepository.findByTechnicianIdAndRouteDate(command.technicianId(), command.date())
                .map(TechnicianRoute::isStarted).orElse(false);
        if (started && command.date().equals(LocalDate.now(clock))) notifyNextStop(command.technicianId(), command.date());
    }

    @Override
    public RouteChange handle(RecordRouteChangeCommand command) {
        return changeRepository.save(new RouteChange(command.contractorId(), command.technicianId(), command.date(),
                command.kind(), command.message()));
    }

    /** Sends "en camino" to the next waiting customer, unless someone is already being attended or notified. */
    private void notifyNextStop(Long technicianId, LocalDate date) {
        var stops = schedulingContextFacade.fetchTechnicianAppointments(technicianId, date).stream()
                .sorted(Comparator.comparing(AppointmentSnapshot::routeOrder, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
        boolean busy = stops.stream().anyMatch(s -> s.isAttending() || (s.isWaiting() && s.onTheWayAt() != null));
        if (busy) return;
        stops.stream().filter(AppointmentSnapshot::isWaiting).findFirst().ifPresent(next -> {
            var now = LocalTime.now(clock);
            int eta = next.estimatedArrival() == null ? 20
                    : (int) Math.max(5, ChronoUnit.MINUTES.between(now, next.estimatedArrival()));
            schedulingContextFacade.notifyTechnicianOnTheWay(next.id(), Math.min(eta, 180));
        });
    }

    private LocalTime departureFor(LocalDate date) {
        var now = LocalDateTime.now(clock);
        if (date.equals(now.toLocalDate()) && now.toLocalTime().isAfter(WORKDAY_START))
            return now.toLocalTime().truncatedTo(ChronoUnit.MINUTES);
        return WORKDAY_START;
    }

    private RouteStopInput toInput(AppointmentSnapshot a) {
        var zone = clock.getZone();
        StopState state;
        LocalTime eventTime = null;
        if (a.isClosed()) {
            state = StopState.CLOSED;
            if (a.closedAt() != null) eventTime = LocalTime.ofInstant(a.closedAt(), zone);
        } else if (a.isAttending()) {
            state = StopState.IN_PROGRESS;
            if (a.startedAt() != null) eventTime = LocalTime.ofInstant(a.startedAt(), zone);
        } else {
            state = StopState.WAITING;
        }
        return new RouteStopInput(a.id(), a.location(), a.windowStart(), a.windowEnd(), state, eventTime);
    }

}
