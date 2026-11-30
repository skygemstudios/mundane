package com.akaal.skygemstudios.dev.mundane.common.exception;

import java.util.List;

/**
 * Raised when a request (body, path variable or query parameter) fails Jakarta validation.
 */
public class RequestValidationException extends RuntimeException {

    private final transient List<FieldViolation> violations;

    public RequestValidationException(List<FieldViolation> violations) {
        super("Request validation failed");
        this.violations = List.copyOf(violations);
    }

    public RequestValidationException(String field, String message) {
        this(List.of(new FieldViolation(field, message, null)));
    }

    public List<FieldViolation> getViolations() {
        return violations;
    }

    public record FieldViolation(String field, String message, Object rejectedValue) {
    }
}
