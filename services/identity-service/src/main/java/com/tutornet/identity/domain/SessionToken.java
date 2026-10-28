package com.tutornet.identity.domain;

import java.time.Instant;
import java.util.UUID;

public record SessionToken(
        String hash,
        UUID userId,
        UUID familyId,
        long authVersion,
        Instant expiresAt,
        boolean consumed,
        boolean revoked) {
    public boolean usable(Instant now) {
        return !consumed && !revoked && expiresAt.isAfter(now);
    }

    @Override
    public String toString() {
        return "SessionToken[REDACTED]";
    }
}
