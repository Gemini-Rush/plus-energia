package com.pluzenergia.visits.platform.communications.interfaces.rest.resources;

import java.time.Instant;

public record CustomerNotificationResource(Long id, Long appointmentId, String recipientName, String kind, String kindLabel,
                                           String body, Instant sentAt) { }
