package com.tutornet.identity.application.port.out;

import com.tutornet.identity.identity.domain.EncodedPassword;
import java.time.Instant;
import java.util.UUID;

public interface LocalAccountRegistration {
    Ids register(String email, EncodedPassword password, Instant changedAt);

    record Ids(UUID userId, UUID accountId) {}
}
