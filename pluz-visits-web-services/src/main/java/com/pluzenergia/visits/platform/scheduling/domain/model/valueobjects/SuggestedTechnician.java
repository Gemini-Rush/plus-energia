package com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects;

import com.pluzenergia.visits.platform.workforce.interfaces.acl.TechnicianSnapshot;

/**
 * A technician ranked for an appointment, with the reasons used to rank it. {@code distanceKm} is the distance from
 * the technician's base to the customer (null when unknown) and {@code atCapacity} says the daily limit is reached.
 */
public record SuggestedTechnician(TechnicianSnapshot technician, int visitsThatDay, boolean speaksCustomerLanguage,
                                  boolean sameZone, boolean recommended, Double distanceKm, boolean atCapacity) { }
