package com.tutornet.scheduling.domain;

public final class SchedulingFailure extends RuntimeException {
    public enum Kind {
        UNAUTHENTICATED,
        FORBIDDEN,
        INVALID,
        NOT_FOUND,
        CONFLICT,
        DEPENDENCY_UNAVAILABLE
    }

    private final Kind kind;

    public SchedulingFailure(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }
}
