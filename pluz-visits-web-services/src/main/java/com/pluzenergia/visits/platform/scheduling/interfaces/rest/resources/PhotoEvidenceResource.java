package com.pluzenergia.visits.platform.scheduling.interfaces.rest.resources;

import java.time.Instant;

public record PhotoEvidenceResource(String type, String typeLabel, String reviewStatus, String reviewStatusLabel,
                                    String url, String note, Instant receivedAt) { }
