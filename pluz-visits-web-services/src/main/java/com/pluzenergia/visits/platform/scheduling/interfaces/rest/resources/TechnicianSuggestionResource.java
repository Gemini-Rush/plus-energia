package com.pluzenergia.visits.platform.scheduling.interfaces.rest.resources;

import java.util.List;

public record TechnicianSuggestionResource(Long technicianId, String fullName, String initials, String zone,
                                           String zoneLabel, List<String> languages, int visitsThatDay,
                                           boolean speaksCustomerLanguage, boolean sameZone, boolean recommended,
                                           Double distanceKm, boolean atCapacity) { }
