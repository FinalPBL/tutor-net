package com.tutornet.profile.domain.shared;

import java.util.UUID;
import java.time.Instant;

public record ProfileChanged(UUID userId, Kind kind, String displayName, String avatarUrl, Instant updatedAt) {
    public ProfileChanged(UUID userId, Kind kind) {
        this(userId, kind, null, null, null);
    }

    public enum Kind {
        PROFILE,
        RATE
    }
}
