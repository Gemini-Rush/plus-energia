package com.pluzenergia.visits.platform.workforce.domain.model.commands;

import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.GeoLocation;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Language;
import com.pluzenergia.visits.platform.shared.domain.model.valueobjects.Zone;

import java.util.Set;

public record RegisterTechnicianCommand(String fullName, Long userId, Long contractorId, Zone zone,
                                        Set<Language> languages, GeoLocation base, String phone) { }
