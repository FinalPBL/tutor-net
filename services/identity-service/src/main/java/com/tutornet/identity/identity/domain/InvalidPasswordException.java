package com.tutornet.identity.identity.domain;

public final class InvalidPasswordException extends IllegalArgumentException {
    public enum Reason {
        NULL,
        MALFORMED_UNICODE,
        CONTROL_CHARACTER,
        WHITESPACE_ONLY,
        TOO_SHORT,
        TOO_LONG
    }

    private final Reason reason;

    public InvalidPasswordException(Reason reason) {
        super("Invalid password: " + reason);
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }
}
