package com.tutornet.identity.application.port.out;

import com.tutornet.identity.domain.IdentityAccount;
import java.time.Instant;
import java.util.UUID;

public interface AuthTokens {
    String opaque();

    String hash(String raw);

    UUID familyId();

    String access(IdentityAccount account, UUID familyId, Instant now);
}
