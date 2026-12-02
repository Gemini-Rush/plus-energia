package com.pluzenergia.visits.platform.shared.domain.exceptions;

/** Thrown when a requested resource does not exist (HTTP 404). */
public class ResourceNotFoundException extends RuntimeException {
    public ResourceNotFoundException(String message) { super(message); }
}
