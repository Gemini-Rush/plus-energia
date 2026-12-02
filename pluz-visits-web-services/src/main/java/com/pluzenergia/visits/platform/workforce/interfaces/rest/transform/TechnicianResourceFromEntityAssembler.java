package com.pluzenergia.visits.platform.workforce.interfaces.rest.transform;

import com.pluzenergia.visits.platform.workforce.domain.model.aggregates.Technician;
import com.pluzenergia.visits.platform.workforce.interfaces.rest.resources.LanguageResource;
import com.pluzenergia.visits.platform.workforce.interfaces.rest.resources.TechnicianResource;

import java.util.Comparator;

public class TechnicianResourceFromEntityAssembler {
    public static TechnicianResource toResourceFromEntity(Technician t, String contractorName) {
        var languages = t.getLanguages().stream().sorted(Comparator.comparingInt(Enum::ordinal))
                .map(l -> new LanguageResource(l.name(), l.label())).toList();
        return new TechnicianResource(t.getId(), t.getFullName(), t.initials(), t.getZone().name(), t.getZone().label(),
                languages, t.getContractorId(), contractorName, t.getBase().latitude(), t.getBase().longitude(), t.getPhone());
    }
}
