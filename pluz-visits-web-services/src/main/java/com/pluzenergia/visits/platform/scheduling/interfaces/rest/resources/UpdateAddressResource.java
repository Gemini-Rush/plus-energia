package com.pluzenergia.visits.platform.scheduling.interfaces.rest.resources;

/** Any field can be omitted; latitude and longitude must come together. */
public record UpdateAddressResource(String reference, Double latitude, Double longitude) { }
