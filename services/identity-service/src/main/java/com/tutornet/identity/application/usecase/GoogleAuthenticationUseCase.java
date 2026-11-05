package com.tutornet.identity.application.usecase;

import com.tutornet.identity.application.port.in.*;
import com.tutornet.identity.application.port.out.GoogleIdentity;

/** Verify the remote proof before entering the transactional lifecycle operations. */
public final class GoogleAuthenticationUseCase implements GoogleAuthenticationOperations {
    private final GoogleIdentity google;
    private final IdentityLifecycleOperations lifecycle;

    public GoogleAuthenticationUseCase(GoogleIdentity google, IdentityLifecycleOperations lifecycle) {
        this.google = google;
        this.lifecycle = lifecycle;
    }

    public AuthOperations.Tokens login(String token) {
        return lifecycle.completeGoogleLogin(google.verify(token));
    }

    public void link(AccountOperations.Caller caller, String token, String password) {
        lifecycle.completeGoogleLink(caller, google.verify(token), password);
    }
}
