package com.tutornet.aimatching.domain;

import java.util.Optional;

public enum DeliveryMode {
    ONLINE,
    OFFLINE,
    BOTH;

    public static Optional<DeliveryMode> tryParse(String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        return switch (value) {
            case "ONLINE" -> Optional.of(ONLINE);
            case "OFFLINE" -> Optional.of(OFFLINE);
            case "BOTH" -> Optional.of(BOTH);
            default -> Optional.empty();
        };
    }

    public boolean canNarrowTo(DeliveryMode requested) {
        if (requested == null) {
            return false;
        }
        if (this == BOTH) {
            return true;
        }
        return this == requested;
    }

    public boolean isLoosening(DeliveryMode requested) {
        return requested == BOTH && this != BOTH;
    }
}
