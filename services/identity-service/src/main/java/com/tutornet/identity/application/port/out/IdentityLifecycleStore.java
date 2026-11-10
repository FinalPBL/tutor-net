package com.tutornet.identity.application.port.out;

import com.tutornet.identity.application.port.in.IdentityLifecycleOperations.LoginAccount;
import java.time.Instant;
import java.util.*;

public interface IdentityLifecycleStore {
    record EmailChange(
            String email, String hash, long version, Instant createdAt, Instant expiresAt, boolean consumed) {}

    record GoogleCreation(UUID userId, boolean created) {}

    boolean identifierExists(String type, String normalized);

    void username(UUID account, String username, Instant now);

    Optional<EmailChange> emailChange(UUID user);

    void saveEmailChange(UUID user, EmailChange change);

    void changeEmail(UUID user, UUID account, String email, Instant now);

    List<LoginAccount> accounts(UUID user);

    Optional<UUID> googleUser(String subject);

    GoogleCreation createGoogle(String subject, String email, Instant now);

    void linkGoogle(UUID user, String subject, Instant now);

    void unlinkGoogle(UUID user);
}
