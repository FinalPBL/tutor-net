package com.tutornet.socialgraph.adapter.in.web;

import com.tutornet.socialgraph.application.port.in.FollowServicePort;
import com.tutornet.socialgraph.application.port.in.SocialGraphQueryPort;
import com.tutornet.socialgraph.platform.security.CurrentActor;
import com.tutornet.socialgraph.platform.security.CurrentActorProvider;
import java.util.UUID;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me")
public class SocialGraphController {
    private final FollowServicePort follows;
    private final SocialGraphQueryPort queries;
    private final CurrentActorProvider actors;

    public SocialGraphController(
            FollowServicePort follows, SocialGraphQueryPort queries, CurrentActorProvider actors) {
        this.follows = follows;
        this.queries = queries;
        this.actors = actors;
    }

    @GetMapping("/followers")
    public UserPage followers(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return UserPage.from(queries.followers(actorId(), page, size));
    }

    @GetMapping("/following")
    public UserPage following(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return UserPage.from(queries.following(actorId(), page, size));
    }

    @GetMapping("/connections")
    public UserPage connections(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return UserPage.from(queries.connections(actorId(), page, size));
    }

    @PutMapping("/following/{userId}")
    public FollowResponse follow(@PathVariable UUID userId) {
        var result = follows.follow(actorId(), userId);
        return new FollowResponse(result.changed(), result.connected());
    }

    @DeleteMapping("/following/{userId}")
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

    public record UserPage(java.util.List<UUID> items, int page, int size, boolean hasNext) {
        static UserPage from(SocialGraphQueryPort.UserPage page) {
            return new UserPage(page.items(), page.page(), page.size(), page.hasNext());
        }
    }
}
