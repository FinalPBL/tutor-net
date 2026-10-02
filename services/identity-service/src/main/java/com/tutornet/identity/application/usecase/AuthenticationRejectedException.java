package com.tutornet.identity.application.usecase;

/** Same failure for missing account, wrong password, inactive user, or unverified email. */
public final class AuthenticationRejectedException extends RuntimeException {
    public AuthenticationRejectedException() {
        super("Authentication rejected");
    }
}
