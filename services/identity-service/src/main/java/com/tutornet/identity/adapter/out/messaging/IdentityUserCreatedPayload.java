package com.tutornet.identity.adapter.out.messaging;

import java.util.UUID;

/** Payload for the Identity to Profile user-created v1 contract. */
public record IdentityUserCreatedPayload(UUID userId) {
    public IdentityUserCreatedPayload {
        if (userId == null) throw new IllegalArgumentException("userId is required");
    }
}
