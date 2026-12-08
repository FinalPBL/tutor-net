package com.tutornet.profile.domain.shared;

import java.time.Instant;
import java.util.UUID;

public record ProfileChanged(UUID userId, Kind kind, String displayName, String avatarUrl, Instant updatedAt) {
    public ProfileChanged(UUID userId, Kind kind) {
        this(userId, kind, null, null, null);
    }

    public enum Kind {
        PROFILE,
        RATE
    }
}
