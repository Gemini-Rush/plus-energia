package com.pluzenergia.visits.platform.shared.domain.exceptions;

/** Thrown when the authenticated user cannot act on a resource (HTTP 403). */
public class ForbiddenOperationException extends RuntimeException {
    public ForbiddenOperationException(String message) { super(message); }
}
