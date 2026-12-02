package com.pluzenergia.visits.platform.scheduling.interfaces.rest.resources;

public record AddressResource(String street, String reference, String district, String zone, String zoneLabel,
                              Double latitude, Double longitude) { }
