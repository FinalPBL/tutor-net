package com.tutornet.identity.domain;

import java.time.Instant;
import java.util.UUID;

public record ActionToken(
        String hash, UUID userId, String purpose, long authVersion, Instant expiresAt, boolean consumed) {
    public boolean usable(String expected, Instant now, long version) {
        return !consumed && purpose.equals(expected) && expiresAt.isAfter(now) && authVersion == version;
    }

    @Override
    public String toString() {
        return "ActionToken[REDACTED]";
    }
}
