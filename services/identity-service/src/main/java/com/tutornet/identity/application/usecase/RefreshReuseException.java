package com.tutornet.identity.application.usecase;
/** The transaction must commit the family revocation before returning 401. */
public final class RefreshReuseException extends AuthFailure {
    public RefreshReuseException() {
        super(Code.INVALID_TOKEN);
    }
}
