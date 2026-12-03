package com.tutornet.messaging.domain;

/**
 * Business rule violation. The web adapter maps {@link #code()} to an HTTP status, same convention as
 * profile-service.
 */
public final class DomainException extends RuntimeException {
    private final String code;
    private final String field;

    public DomainException(String code, String message, String field) {
        super(message);
        this.code = code;
        this.field = field;
    }

    public String code() {
        return code;
    }

    public String field() {
        return field;
    }

    public static DomainException invalid(String field, String message) {
        return new DomainException("VALIDATION_FAILED", message, field);
    }

    public static DomainException forbidden(String message) {
        return new DomainException("FORBIDDEN", message, null);
    }

    /** A dependency (Marketplace, Firebase) failed: refuse rather than allow (fail-closed, BR-MS-03). */
    public static DomainException unavailable(String message) {
        return new DomainException("DEPENDENCY_UNAVAILABLE", message, null);
    }

    public static DomainException notFound(String message) {
        return new DomainException("NOT_FOUND", message, null);
    }

    public static DomainException conflict(String field, String message) {
        return new DomainException("CONFLICT", message, field);
    }
}
