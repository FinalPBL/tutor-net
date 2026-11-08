package com.tutornet.identity.application.usecase;

public class AuthFailure extends RuntimeException {
    public enum Code {
        EMAIL_EXISTS,
        AUTHENTICATION_FAILED,
        INVALID_TOKEN,
        MAIL_UNAVAILABLE,
        GOOGLE_UNAVAILABLE
    }

    private final Code code;

    public AuthFailure(Code code) {
        super(code.name());
        this.code = code;
    }

    public Code code() {
        return code;
    }
}
