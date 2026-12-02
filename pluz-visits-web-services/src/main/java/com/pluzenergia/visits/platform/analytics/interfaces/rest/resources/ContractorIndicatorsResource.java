package com.pluzenergia.visits.platform.analytics.interfaces.rest.resources;

import java.time.LocalDate;
import java.util.List;

public record ContractorIndicatorsResource(String period, LocalDate from, LocalDate to, CountsResource counts,
                                           CountsResource previousCounts, PresenceResource presence,
                                           SparklinesResource sparklines, List<TrendPointResource> trend,
                                           List<FunnelStepResource> funnel, List<ZonePresenceResource> presenceByZone,
                                           List<LanguageShareResource> languages,
                                           List<TechnicianPerformanceResource> technicians,
                                           int unassignedAppointments, int notContactedCustomers) { }
