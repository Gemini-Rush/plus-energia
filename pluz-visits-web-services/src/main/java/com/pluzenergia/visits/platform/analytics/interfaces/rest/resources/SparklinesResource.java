package com.pluzenergia.visits.platform.analytics.interfaces.rest.resources;

import java.util.List;

public record SparklinesResource(List<Integer> attended, List<Integer> pending, List<Integer> rescheduled, List<Integer> absent) { }
