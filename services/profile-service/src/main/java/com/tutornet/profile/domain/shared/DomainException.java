package com.tutornet.profile.domain.shared;

public final class DomainException extends RuntimeException {
    private final String code, field;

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

    public static DomainException missing() {
        return new DomainException("RESOURCE_NOT_FOUND", "Resource not found", null);
    }

    public static DomainException state(String message) {
        return new DomainException("INVALID_STATE", message, null);
    }
}
