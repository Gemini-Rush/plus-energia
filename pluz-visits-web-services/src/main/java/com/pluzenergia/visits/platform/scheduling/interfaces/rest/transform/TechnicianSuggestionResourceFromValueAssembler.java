package com.pluzenergia.visits.platform.scheduling.interfaces.rest.transform;

import com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects.SuggestedTechnician;
import com.pluzenergia.visits.platform.scheduling.interfaces.rest.resources.TechnicianSuggestionResource;

import java.util.Arrays;
import java.util.Comparator;
import java.util.stream.Collectors;

public class TechnicianSuggestionResourceFromValueAssembler {
    public static TechnicianSuggestionResource toResource(SuggestedTechnician s) {
        var t = s.technician();
        var initials = Arrays.stream(t.fullName().split("\\s+")).limit(2).map(w -> w.substring(0, 1).toUpperCase())
                .collect(Collectors.joining());
        var languages = t.languages().stream().sorted(Comparator.comparingInt(Enum::ordinal)).map(l -> l.label()).toList();
        return new TechnicianSuggestionResource(t.id(), t.fullName(), initials, t.zone().name(), t.zone().label(), languages,
                s.visitsThatDay(), s.speaksCustomerLanguage(), s.sameZone(), s.recommended(), s.distanceKm(), s.atCapacity());
    }
}
