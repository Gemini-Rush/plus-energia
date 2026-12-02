package com.pluzenergia.visits.platform.scheduling.domain.services;

import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.SuggestedTechnician;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Language;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Zone;
import com.pluzenergia.visits.platform.workforce.interfaces.acl.TechnicianSnapshot;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Ranks technicians for an appointment: first those who speak the customer's language, then those
 * working in the same zone, then those with fewer visits that day. The first one is the suggestion.
 */
public final class TechnicianSuggestionPolicy {

    private TechnicianSuggestionPolicy() { }

    public static List<SuggestedTechnician> rank(List<TechnicianSnapshot> technicians, Language language, Zone zone,
                                                 Map<Long, Integer> visitsByTechnician) {
        var ranked = technicians.stream()
                .sorted(Comparator
                        .comparing((TechnicianSnapshot t) -> t.speaks(language) ? 0 : 1)
                        .thenComparing(t -> t.zone() == zone ? 0 : 1)
                        .thenComparing(t -> visitsByTechnician.getOrDefault(t.id(), 0))
                        .thenComparing(TechnicianSnapshot::fullName))
                .toList();
        return java.util.stream.IntStream.range(0, ranked.size())
                .mapToObj(i -> {
                    var t = ranked.get(i);
                    return new SuggestedTechnician(t, visitsByTechnician.getOrDefault(t.id(), 0), t.speaks(language),
                            t.zone() == zone, i == 0);
                }).toList();
    }
}
