package com.tutornet.feed.adapter.in.web;

import com.tutornet.feed.application.port.in.FeedPage;
import com.tutornet.feed.application.port.in.FeedQuery;
import com.tutornet.feed.application.port.in.FeedQueryUseCasePort;
import com.tutornet.feed.domain.FeedItemType;
import com.tutornet.feed.platform.security.CurrentActor;
import com.tutornet.feed.platform.security.CurrentActorProvider;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/feed")
public class FeedController {
    private final FeedQueryUseCasePort feed;
    private final CurrentActorProvider actors;

    public FeedController(FeedQueryUseCasePort feed, CurrentActorProvider actors) {
        this.feed = feed;
        this.actors = actors;
    }

    @GetMapping
    public FeedPage getFeed(
            @RequestParam(required = false) String itemType,
            @RequestParam(defaultValue = "20") int limit,
            @RequestParam(required = false) String cursor) {
        CurrentActor actor = actors.current();
        if (!actor.authenticated()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        if (!actor.authorities().contains("ROLE_LEARNER")
                && !actor.authorities().contains("ROLE_TUTOR")) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        if (limit < 1 || limit > 50) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "limit must be between 1 and 50");
        }
        UUID viewerId;
        try {
            viewerId = UUID.fromString(actor.id());
        } catch (RuntimeException ex) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "authenticated subject must be a user UUID");
        }
        FeedItemType type = parseType(itemType);
        try {
            return feed.getFeed(viewerId, new FeedQuery(type, limit, cursor));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        }
    }

    private static FeedItemType parseType(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return FeedItemType.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "itemType must be SOCIAL_POST or TUTORING_OPPORTUNITY", ex);
        }
    }
}
