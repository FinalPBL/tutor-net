package com.tutornet.marketplace.domain;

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

    public static DomainException state(String message) {
        return new DomainException("INVALID_STATE", message, null);
    }

    public static DomainException forbidden(String message) {
        return new DomainException("FORBIDDEN", message, null);
    }

    public static DomainException duplicate(String message) {
        return new DomainException("DUPLICATE", message, null);
    }

    public static DomainException unavailable(String message) {
        return new DomainException("DEPENDENCY_UNAVAILABLE", message, null);
    }
}
