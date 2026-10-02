package com.tutornet.identity.identity.domain;

public class InvalidEmailIdentifierException extends IllegalArgumentException {

    public enum Reason {
        NULL,
        BLANK,
        TOO_LONG,
        MALFORMED
    }

    private final Reason reason;

    public InvalidEmailIdentifierException(Reason reason) {
        super("Invalid email identifier: " + reason);
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }
}
