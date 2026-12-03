package com.pluzenergia.visits.platform.scheduling.domain.services;

import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.SuggestedTechnician;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.GeoLocation;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Language;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Zone;
import com.pluzenergia.visits.platform.workforce.interfaces.acl.TechnicianSnapshot;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Ranks technicians for an appointment. Technicians who already reached the daily limit go last. Among the rest:
 * first those who speak the customer's language, then the closest base to the customer's location, then those
 * working in the same zone, then those with fewer visits that day. The first one is the suggestion.
 */
public final class TechnicianSuggestionPolicy {

    /** Visits a technician can take in one day. Beyond it the technician is no longer suggested. */
    public static final int MAX_VISITS_PER_DAY = 20;

    private TechnicianSuggestionPolicy() { }

    public static List<SuggestedTechnician> rank(List<TechnicianSnapshot> technicians, Language language, Zone zone,
                                                 Map<Long, Integer> visitsByTechnician) {
        return rank(technicians, language, zone, null, visitsByTechnician);
    }

    /** {@code customerLocation} may be null: without it, distance does not take part in the ranking. */
    public static List<SuggestedTechnician> rank(List<TechnicianSnapshot> technicians, Language language, Zone zone,
                                                 GeoLocation customerLocation, Map<Long, Integer> visitsByTechnician) {
        var ranked = technicians.stream()
                .sorted(Comparator
                        .comparing((TechnicianSnapshot t) -> isFull(t, visitsByTechnician) ? 1 : 0)
                        .thenComparing(t -> t.speaks(language) ? 0 : 1)
                        .thenComparing(t -> distanceKm(t, customerLocation) == null ? 0.0 : distanceKm(t, customerLocation))
                        .thenComparing(t -> t.zone() == zone ? 0 : 1)
                        .thenComparing(t -> visitsByTechnician.getOrDefault(t.id(), 0))
                        .thenComparing(TechnicianSnapshot::fullName))
                .toList();
        return java.util.stream.IntStream.range(0, ranked.size())
                .mapToObj(i -> {
                    var t = ranked.get(i);
                    boolean full = isFull(t, visitsByTechnician);
                    return new SuggestedTechnician(t, visitsByTechnician.getOrDefault(t.id(), 0), t.speaks(language),
                            t.zone() == zone, i == 0 && !full, distanceKm(t, customerLocation), full);
                }).toList();
    }

    private static boolean isFull(TechnicianSnapshot t, Map<Long, Integer> visitsByTechnician) {
        return visitsByTechnician.getOrDefault(t.id(), 0) >= MAX_VISITS_PER_DAY;
    }

    private static Double distanceKm(TechnicianSnapshot t, GeoLocation customerLocation) {
        if (customerLocation == null || t.base() == null) return null;
        return Math.round(t.base().distanceKmTo(customerLocation) * 10.0) / 10.0;
    }
}
