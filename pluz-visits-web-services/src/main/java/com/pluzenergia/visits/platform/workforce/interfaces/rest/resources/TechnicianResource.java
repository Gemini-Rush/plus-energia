package com.pluzenergia.visits.platform.workforce.interfaces.rest.resources;

import java.util.List;

public record TechnicianResource(Long id, String fullName, String initials, String zone, String zoneLabel,
                                 List<LanguageResource> languages, Long contractorId, String contractorName,
                                 Double baseLatitude, Double baseLongitude, String phone) { }
