package com.tutornet.profile.application.error;

public class ApiException extends RuntimeException {
    public final int status;
    public final String code;
    public final String field;

    public ApiException(int status, String code, String message) {
        this(status, code, message, null);
    }

    public ApiException(int status, String code, String message, String field) {
        super(message);
        this.status = status;
        this.code = code;
        this.field = field;
    }

    public static ApiException invalid(String field, String message) {
        return new ApiException(422, "VALIDATION_FAILED", message, field);
    }

    public static ApiException missing() {
        return new ApiException(404, "RESOURCE_NOT_FOUND", "Resource not found");
    }
}
