package com.pluzenergia.visits.platform.analytics.interfaces.rest.resources;

/** value is null when there are no performed visits yet. */
public record PresenceResource(Integer value, int baseline, int goal, int gapToGoal, boolean goalReached) { }
