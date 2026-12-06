package com.tutornet.identity.application.port.out;

import com.tutornet.identity.domain.*;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface IdentityStore {
    record RegistrationResult(IdentityAccount account, boolean created) {}

    RegistrationResult register(String email, String hash, Instant now);

    Optional<IdentityAccount> lockByEmail(String normalized);

    Optional<IdentityAccount> lockUser(UUID userId);

    Optional<IdentityAccount> findUser(UUID userId);

    boolean userCreatedBefore(UUID userId, Instant cutoff);

    void recordLogin(UUID user, String provider, Instant now);

    Optional<SessionToken> session(String hash);

    void addSession(SessionToken session, Instant now);

    void consumeSession(String hash);

    void revokeFamily(UUID familyId);

    Optional<ActionToken> action(String hash);

    boolean actionRecentlySent(UUID userId, String purpose, Instant since);

    void addAction(ActionToken token, Instant now);

    void consumeAction(String hash);

    void verifyEmail(UUID userId, Instant now);

    void resetPassword(UUID userId, String hash, Instant now);

    /**
     * Replaces the password of an unverified account and consumes its VERIFY_EMAIL links, without
     * touching auth_version, so RESET_PASSWORD links already in the owner's mailbox stay usable.
     */
    void disableUnverifiedCredential(UUID userId, String hash, Instant now);

    int deleteExpiredTokens(Instant now, int batchSize);

    boolean sessionActive(UUID userId, UUID familyId, long version, Instant now);
}
