package com.tutornet.identity.authentication.application;

/** Internal data/invariant error, never an authentication response. */
public final class InvalidStoredCredentialException extends IllegalStateException {
    public InvalidStoredCredentialException() {
        super("Invalid stored password credential");
    }
}
