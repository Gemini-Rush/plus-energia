package com.pluzenergia.visits.platform.shared.domain.exceptions;

/** Thrown when an operation breaks a business rule of the domain (HTTP 409). */
public class BusinessRuleViolationException extends RuntimeException {
    public BusinessRuleViolationException(String message) { super(message); }
}
