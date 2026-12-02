package com.pluzenergia.visits.platform.analytics.interfaces.rest.resources;

/** conversion is the percent of the previous step (null for the first step). */
public record FunnelStepResource(String label, int value, Integer conversion) { }
