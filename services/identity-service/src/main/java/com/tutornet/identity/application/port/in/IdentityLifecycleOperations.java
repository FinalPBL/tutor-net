package com.tutornet.identity.application.port.in;

import com.tutornet.identity.application.port.in.AccountOperations.Caller;
import java.util.List;
import java.util.UUID;

public interface IdentityLifecycleOperations {
    record Availability(String username, boolean available) {}

    record LoginAccount(UUID accountId, String provider, boolean passwordAvailable) {}

    Availability availability(String username);

    void username(Caller caller, String username, String password);

    void requestEmail(Caller caller, String email, String password);

    void resendEmail(Caller caller);

    void confirmEmail(Caller caller, String token);

    List<LoginAccount> accounts(Caller caller);

    AuthOperations.Tokens completeGoogleLogin(com.tutornet.identity.application.port.out.GoogleIdentity.Proof proof);

    void completeGoogleLink(
            Caller caller, com.tutornet.identity.application.port.out.GoogleIdentity.Proof proof, String password);

    void unlinkGoogle(Caller caller, String password);
}
