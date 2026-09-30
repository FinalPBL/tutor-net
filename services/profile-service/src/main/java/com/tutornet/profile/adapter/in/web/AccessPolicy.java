package com.tutornet.profile.adapter.in.web;

import com.tutornet.profile.application.error.ApiException;
import com.tutornet.profile.application.port.out.IdentityClient;
import java.util.UUID;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

@Component
public class AccessPolicy {
    private final com.tutornet.profile.application.port.in.AccessServicePort access;

    private final com.tutornet.profile.platform.security.CurrentActorProvider actor;

    public AccessPolicy(
            com.tutornet.profile.application.port.in.AccessServicePort access,
            com.tutornet.profile.platform.security.CurrentActorProvider actor) {
        this.actor = actor;
        this.access = access;
    }

    public UUID user(Jwt jwt) {
        try {
            return UUID.fromString(actor.current().id());
        } catch (Exception e) {
            throw new ApiException(401, "UNAUTHENTICATED", "Invalid user token");
        }
    }

    public IdentityClient.AccessContext owner(UUID id, String role) {
        return access.owner(id, role);
    }

    public void reader(UUID id) {
        access.reader(id);
    }

    public void visibleOwner(UUID id, String role) {
        access.visibleOwner(id, role);
    }
}
