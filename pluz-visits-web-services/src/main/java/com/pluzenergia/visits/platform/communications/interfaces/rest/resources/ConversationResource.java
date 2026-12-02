package com.pluzenergia.visits.platform.communications.interfaces.rest.resources;

import java.util.List;

public record ConversationResource(Long appointmentId, boolean open, List<String> quickReplies,
                                   List<ConversationMessageResource> messages) { }
