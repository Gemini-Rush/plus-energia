package com.pluzenergia.visits.platform.communications.interfaces.rest.resources;

import java.time.Instant;

public record ConversationMessageResource(Long id, Long appointmentId, String sender, String body, Instant sentAt) { }
