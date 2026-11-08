package com.tutornet.identity.application.usecase;

public final class AccountFailure extends RuntimeException {
    public enum Code {
        FORBIDDEN,
        NOT_FOUND,
        INVALID_INPUT,
        STATE_CONFLICT,
        LAST_ADMIN
    }

    private final Code code;

    public AccountFailure(Code code) {
        super(code.name());
        this.code = code;
    }

    public Code code() {
        return code;
    }
}
