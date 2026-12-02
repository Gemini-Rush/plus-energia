package com.pluzenergia.visits.platform.workforce.interfaces.acl;

import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.GeoLocation;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Language;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Zone;

import java.util.Set;

/** Read-only view of a technician shared with other bounded contexts. */
public record TechnicianSnapshot(Long id, String fullName, Long userId, Long contractorId, Zone zone,
                                 Set<Language> languages, GeoLocation base) {
    public boolean speaks(Language language) { return languages.contains(language); }
}
