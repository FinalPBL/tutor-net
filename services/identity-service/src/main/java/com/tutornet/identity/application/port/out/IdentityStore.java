package com.tutornet.identity.application.port.out;

import com.tutornet.identity.domain.*;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface IdentityStore {
    record RegistrationResult(IdentityAccount account, boolean created) {}

    record PendingRegistration(String email, Instant expiresAt, boolean consumed) {}

    boolean addRegistration(String email, String tokenHash, Instant now, Instant expiresAt);

    boolean registrationEligible(String email);

    Optional<PendingRegistration> lockRegistration(String tokenHash);

    void consumeRegistrations(String email);

    RegistrationResult register(String email, String hash, Instant now);

    Optional<IdentityAccount> lockByEmail(String normalized);

    Optional<IdentityAccount> lockUser(UUID userId);

    Optional<IdentityAccount> findUser(UUID userId);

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

    int deleteExpiredTokens(Instant now, int batchSize);

    boolean sessionActive(UUID userId, UUID familyId, long version, Instant now);
}
