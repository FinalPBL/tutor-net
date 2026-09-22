package com.tutornet.profile.domain.shared;

import java.util.UUID;

public record ProfileChanged(UUID userId, Kind kind) {
    public enum Kind {
        PROFILE,
        RATE
    }
}
