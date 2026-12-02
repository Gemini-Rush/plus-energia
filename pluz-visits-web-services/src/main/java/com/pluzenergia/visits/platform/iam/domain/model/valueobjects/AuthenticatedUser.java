package com.pluzenergia.visits.platform.iam.domain.model.valueobjects;

import com.pluzenergia.visits.platform.iam.domain.model.aggregates.User;

/** Result of a successful sign in: the user and the issued bearer token. */
public record AuthenticatedUser(User user, String token) { }
