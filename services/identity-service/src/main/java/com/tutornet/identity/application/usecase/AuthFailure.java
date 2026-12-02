package com.tutornet.identity.application.usecase;

public class AuthFailure extends RuntimeException {
    public enum Code {
        EMAIL_EXISTS,
        AUTHENTICATION_FAILED,
        INVALID_TOKEN,
        MAIL_UNAVAILABLE,
        GOOGLE_UNAVAILABLE,
        RATE_LIMITED
    }

    private final Code code;
    private final long retryAfterSeconds;

    public AuthFailure(Code code) {
        this(code, 0);
    }

    public AuthFailure(Code code, long retryAfterSeconds) {
        super(code.name());
        this.code = code;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    /** Seconds until a RATE_LIMITED caller may retry; 0 when not applicable. */
    public long retryAfterSeconds() {
        return retryAfterSeconds;
    }

    public Code code() {
        return code;
    }
}
