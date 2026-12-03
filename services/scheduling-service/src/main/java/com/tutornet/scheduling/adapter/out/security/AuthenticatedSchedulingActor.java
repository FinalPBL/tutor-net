package com.tutornet.scheduling.adapter.out.security;

import com.tutornet.scheduling.application.port.out.SchedulingActor;
import com.tutornet.scheduling.platform.security.CurrentActorProvider;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class AuthenticatedSchedulingActor implements SchedulingActor {
    private final CurrentActorProvider provider;

    public AuthenticatedSchedulingActor(CurrentActorProvider provider) {
        this.provider = provider;
    }

    @Override
    public Actor current() {
        var actor = provider.current();
        if (actor == null || !actor.authenticated() || actor.id() == null) return new Actor(null, Set.of(), false);
        try {
            return new Actor(UUID.fromString(actor.id()), actor.authorities(), true);
        } catch (IllegalArgumentException e) {
            return new Actor(null, Set.of(), false);
        }
    }
}
