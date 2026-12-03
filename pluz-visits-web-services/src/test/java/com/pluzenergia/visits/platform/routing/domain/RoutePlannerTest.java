package com.pluzenergia.visits.platform.routing.domain;

import com.pluzenergia.visits.platform.routing.domain.model.valueobjects.PlannedStop;
import com.pluzenergia.visits.platform.routing.domain.model.valueobjects.RouteStopInput;
import com.pluzenergia.visits.platform.routing.domain.model.valueobjects.StopState;
import com.pluzenergia.visits.platform.routing.domain.services.RoutePlanner;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.GeoLocation;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RoutePlannerTest {

    private static final GeoLocation BASE = new GeoLocation(-12.000, -77.060);
    private final RoutePlanner planner = new RoutePlanner();

    private static RouteStopInput waiting(long id, double lat, double lng, int hour) {
        return new RouteStopInput(id, new GeoLocation(lat, lng), LocalTime.of(hour, 0), LocalTime.of(hour + 2, 0), StopState.WAITING, null);
    }

    @Test
    void earlierWindowsGoFirstEvenIfFarther() {
        var near10 = waiting(1, -12.001, -77.061, 10);
        var far9 = waiting(2, -11.960, -77.050, 9);
        var plan = planner.plan(BASE, LocalTime.of(8, 0), List.of(near10, far9));
        assertThat(plan).extracting(PlannedStop::appointmentId).containsExactly(2L, 1L);
    }

    @Test
    void sameWindowPicksTheClosestFirst() {
        var far = waiting(1, -11.950, -77.040, 9);
        var near = waiting(2, -12.002, -77.062, 9);
        var plan = planner.plan(BASE, LocalTime.of(8, 0), List.of(far, near));
        assertThat(plan).extracting(PlannedStop::appointmentId).containsExactly(2L, 1L);
    }

    @Test
    void etaNeverPrecedesTheWindowAndOrdersAreConsecutive() {
        var plan = planner.plan(BASE, LocalTime.of(8, 0), List.of(waiting(1, -12.01, -77.07, 9), waiting(2, -12.02, -77.08, 13)));
        assertThat(plan.get(0).estimatedArrival()).isEqualTo(LocalTime.of(9, 0));
        assertThat(plan.get(1).estimatedArrival()).isEqualTo(LocalTime.of(13, 0));
        assertThat(plan).extracting(PlannedStop::order).containsExactly(1, 2);
    }

    @Test
    void closedVisitsKeepTheirPlaceAndHaveNoEta() {
        var closed = new RouteStopInput(5L, new GeoLocation(-12.0, -77.06), LocalTime.of(9, 0), LocalTime.of(11, 0),
                StopState.CLOSED, LocalTime.of(9, 40));
        var inProgress = new RouteStopInput(6L, new GeoLocation(-12.01, -77.06), LocalTime.of(10, 0), LocalTime.of(12, 0),
                StopState.IN_PROGRESS, LocalTime.of(10, 5));
        var next = waiting(7, -12.02, -77.06, 10);
        var plan = planner.plan(BASE, LocalTime.of(10, 10), List.of(next, inProgress, closed));
        assertThat(plan).extracting(PlannedStop::appointmentId).containsExactly(5L, 6L, 7L);
        assertThat(plan.get(0).estimatedArrival()).isNull();
        // Next visit: after the 40 minute service of the visit in progress plus travel time.
        assertThat(plan.get(2).estimatedArrival()).isAfter(LocalTime.of(10, 45));
    }

    @Test
    void travelTimeHasAMinimumBetweenDifferentPoints() {
        assertThat(planner.travelMinutes(0.0)).isZero();
        assertThat(planner.travelMinutes(0.5)).isEqualTo(5);
        assertThat(planner.travelMinutes(11.0)).isEqualTo(39);
    }

    @Test
    void theTechnicianOrderWinsOverTheGreedyOne() {
        var near = waiting(1, -12.001, -77.061, 9);
        var far = waiting(2, -11.960, -77.050, 9);
        var plan = planner.plan(BASE, LocalTime.of(8, 0), List.of(near, far), List.of(2L, 1L));
        assertThat(plan).extracting(PlannedStop::appointmentId).containsExactly(2L, 1L);
        assertThat(plan).extracting(PlannedStop::order).containsExactly(1, 2);
        assertThat(plan.get(1).estimatedArrival()).isAfter(plan.get(0).estimatedArrival());
    }

    @Test
    void visitsNotInTheTechnicianOrderGoAfterItAndClosedOnesKeepTheirPlace() {
        var closed = new RouteStopInput(5L, new GeoLocation(-12.0, -77.06), LocalTime.of(9, 0), LocalTime.of(11, 0),
                StopState.CLOSED, LocalTime.of(9, 30));
        var chosen = waiting(1, -11.960, -77.050, 10);
        var added = waiting(2, -12.001, -77.061, 9);
        var plan = planner.plan(BASE, LocalTime.of(8, 0), List.of(added, chosen, closed), List.of(1L, 99L));
        assertThat(plan).extracting(PlannedStop::appointmentId).containsExactly(5L, 1L, 2L);
    }
}
