package com.tutornet.notification.domain;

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

    public static DomainException missing(String message) {
        return new DomainException("RESOURCE_NOT_FOUND", message, null);
    }
}
