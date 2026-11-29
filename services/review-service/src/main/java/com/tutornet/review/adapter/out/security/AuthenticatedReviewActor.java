package com.tutornet.review.adapter.out.security;

import com.tutornet.review.application.port.out.ReviewActor;
import com.tutornet.review.platform.security.CurrentActorProvider;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class AuthenticatedReviewActor implements ReviewActor {
    private final CurrentActorProvider provider;

    public AuthenticatedReviewActor(CurrentActorProvider provider) {
        this.provider = provider;
    }

    public Actor current() {
        var actor = provider.current();
        if (!actor.authenticated() || actor.id() == null) return new Actor(null, false);
        try {
            return new Actor(UUID.fromString(actor.id()), actor.authorities().contains("ROLE_ADMIN"));
        } catch (IllegalArgumentException e) {
            return new Actor(null, false);
        }
    }
}
