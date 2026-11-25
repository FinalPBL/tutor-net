package com.tutornet.feed.application.port.in;

import com.tutornet.feed.domain.FeedItemType;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record FeedItemView(
        UUID itemId,
        FeedItemType itemType,
        UUID sourceId,
        UUID authorUserId,
        boolean followedAuthor,
        Instant publishedAt,
        Map<String, Object> payload) {}
