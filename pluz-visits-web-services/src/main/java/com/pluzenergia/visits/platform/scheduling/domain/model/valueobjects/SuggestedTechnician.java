package com.pluzenergia.visits.platform.scheduling.domain.model.valueobjects;

import com.pluzenergia.visits.platform.workforce.interfaces.acl.TechnicianSnapshot;

/** A technician ranked for an appointment, with the reasons used to rank it. */
public record SuggestedTechnician(TechnicianSnapshot technician, int visitsThatDay, boolean speaksCustomerLanguage,
                                  boolean sameZone, boolean recommended) { }
