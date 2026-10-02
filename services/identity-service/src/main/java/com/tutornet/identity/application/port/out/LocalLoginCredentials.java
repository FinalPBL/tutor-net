package com.tutornet.identity.application.port.out;

import com.tutornet.identity.identity.domain.PasswordCredential;
import com.tutornet.identity.identity.domain.UserStatus;
import java.util.Optional;
import java.util.UUID;

public interface LocalLoginCredentials {
    Optional<Candidate> findByNormalizedEmail(String normalizedEmail);

    record Candidate(
            UUID userId, UUID accountId, UserStatus status, boolean emailVerified, PasswordCredential credential) {}
}
