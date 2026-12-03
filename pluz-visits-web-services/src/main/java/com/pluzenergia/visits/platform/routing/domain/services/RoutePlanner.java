package com.pluzenergia.visits.platform.routing.domain.services;

import com.pluzenergia.visits.platform.routing.domain.model.valueobjects.PlannedStop;
import com.pluzenergia.visits.platform.routing.domain.model.valueobjects.RouteStopInput;
import com.pluzenergia.visits.platform.routing.domain.model.valueobjects.StopState;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.GeoLocation;

import java.time.LocalTime;
import java.util.*;

/**
 * Orders the visits of a technician for one day.
 * <ul>
 *   <li>Closed visits keep their place at the start, in the order they were closed.</li>
 *   <li>The visit in progress comes next.</li>
 *   <li>Waiting visits follow the technician's own order when one was set (see {@code preferredOrder});
 *       the rest are chosen greedily: the next one is the visit the technician can reach first,
 *       respecting the start of its time window; ties go to the closest one.</li>
 * </ul>
 * ETA uses straight-line distance, an average urban speed and a fixed service time per visit.
 */
public class RoutePlanner {

    public static final double DEFAULT_SPEED_KMH = 22.0;
    public static final int DEFAULT_SERVICE_MINUTES = 40;
    /** Straight lines are shorter than streets; this factor approximates the real path. */
    private static final double ROAD_FACTOR = 1.3;

    private final double speedKmh;
    private final int serviceMinutes;

    public RoutePlanner() { this(DEFAULT_SPEED_KMH, DEFAULT_SERVICE_MINUTES); }

    public RoutePlanner(double speedKmh, int serviceMinutes) {
        if (speedKmh <= 0 || serviceMinutes < 0) throw new IllegalArgumentException("Invalid planner parameters");
        this.speedKmh = speedKmh;
        this.serviceMinutes = serviceMinutes;
    }

    public List<PlannedStop> plan(GeoLocation start, LocalTime departure, List<RouteStopInput> stops) {
        return plan(start, departure, stops, List.of());
    }

    /**
     * @param preferredOrder appointment ids in the order the technician chose. Waiting visits in it go first, in that
     *                       order; visits not in it (new assignments) follow, chosen greedily. Ids that are no longer
     *                       waiting are ignored.
     */
    public List<PlannedStop> plan(GeoLocation start, LocalTime departure, List<RouteStopInput> stops, List<Long> preferredOrder) {
        var result = new ArrayList<PlannedStop>();
        var closed = stops.stream().filter(s -> s.state() == StopState.CLOSED)
                .sorted(Comparator.comparing(RouteStopInput::eventTime, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(RouteStopInput::windowStart))
                .toList();
        var inProgress = stops.stream().filter(s -> s.state() == StopState.IN_PROGRESS).toList();
        var waiting = new ArrayList<>(stops.stream().filter(s -> s.state() == StopState.WAITING).toList());

        int order = 1;
        GeoLocation position = start;
        LocalTime cursor = departure;
        for (var stop : closed) {
            result.add(new PlannedStop(stop.appointmentId(), order++, null));
            position = stop.location();
        }
        for (var stop : inProgress) {
            result.add(new PlannedStop(stop.appointmentId(), order++, stop.eventTime()));
            position = stop.location();
            var finish = (stop.eventTime() == null ? cursor : stop.eventTime()).plusMinutes(serviceMinutes);
            if (finish.isAfter(cursor)) cursor = finish;
        }
        while (!waiting.isEmpty()) {
            RouteStopInput best = null;
            LocalTime bestArrival = null;
            double bestDistance = Double.MAX_VALUE;
            var chosen = waiting.stream().filter(w -> preferredOrder.contains(w.appointmentId()))
                    .min(Comparator.comparingInt(w -> preferredOrder.indexOf(w.appointmentId()))).orElse(null);
            for (var candidate : chosen == null ? waiting : List.of(chosen)) {
                double distance = position.distanceKmTo(candidate.location());
                var arrival = cursor.plusMinutes(travelMinutes(distance));
                if (candidate.windowStart() != null && arrival.isBefore(candidate.windowStart())) arrival = candidate.windowStart();
                boolean better = best == null || arrival.isBefore(bestArrival)
                        || (arrival.equals(bestArrival) && distance < bestDistance);
                if (better) {
                    best = candidate;
                    bestArrival = arrival;
                    bestDistance = distance;
                }
            }
            result.add(new PlannedStop(best.appointmentId(), order++, bestArrival));
            waiting.remove(best);
            position = best.location();
            cursor = bestArrival.plusMinutes(serviceMinutes);
        }
        return result;
    }

    /** Travel minutes for a straight-line distance, rounded up, at least 5 minutes between different points. */
    public long travelMinutes(double distanceKm) {
        if (distanceKm < 0.05) return 0;
        return Math.max(5, (long) Math.ceil(distanceKm * ROAD_FACTOR / speedKmh * 60));
    }
}
