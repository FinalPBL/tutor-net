package com.tutornet.review.domain;

public class ReviewFailure extends RuntimeException {
    public enum Kind {
        UNAUTHENTICATED,
        FORBIDDEN,
        NOT_FOUND,
        DUPLICATE,
        DEPENDENCY_UNAVAILABLE,
        INVALID
    }

    private final Kind kind;

    public ReviewFailure(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }
}
