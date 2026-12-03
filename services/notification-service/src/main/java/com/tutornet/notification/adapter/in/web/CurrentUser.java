package com.tutornet.notification.adapter.in.web;

import com.tutornet.notification.platform.security.CurrentActorProvider;
import java.util.UUID;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.stereotype.Component;

/** The signed-in user's id: the JWT subject issued by Identity. Never taken from the request. */
@Component
public class CurrentUser {

    private final CurrentActorProvider actors;

    public CurrentUser(CurrentActorProvider actors) {
        this.actors = actors;
    }

    public UUID id() {
        try {
            return UUID.fromString(actors.current().id());
        } catch (RuntimeException e) {
            throw new AuthenticationCredentialsNotFoundException("A signed-in user is required");
        }
    }
}
