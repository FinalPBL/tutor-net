package com.tutornet.socialgraph.adapter.in.web;

import com.tutornet.socialgraph.application.port.in.FollowServicePort;
import com.tutornet.socialgraph.platform.security.CurrentActor;
import com.tutornet.socialgraph.platform.security.CurrentActorProvider;
import java.util.UUID;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me/following")
public class SocialGraphController {
    private final FollowServicePort follows;
    private final CurrentActorProvider actors;

    public SocialGraphController(FollowServicePort follows, CurrentActorProvider actors) {
        this.follows = follows;
        this.actors = actors;
    }

    @PutMapping("/{userId}")
    public FollowResponse follow(@PathVariable UUID userId) {
        var result = follows.follow(actorId(), userId);
        return new FollowResponse(result.changed(), result.connected());
    }

    @DeleteMapping("/{userId}")
    public FollowResponse unfollow(@PathVariable UUID userId) {
        var result = follows.unfollow(actorId(), userId);
        return new FollowResponse(result.changed(), result.connected());
    }

    private UUID actorId() {
        CurrentActor actor = actors.current();
        if (actor == null || !actor.authenticated() || actor.id() == null) {
            throw new BadCredentialsException("Authenticated user identity is missing.");
        }
        try {
            return UUID.fromString(actor.id());
        } catch (IllegalArgumentException ex) {
            throw new BadCredentialsException("Authenticated user identity is not a UUID.", ex);
        }
    }

    public record FollowResponse(boolean changed, boolean connected) {}
}
