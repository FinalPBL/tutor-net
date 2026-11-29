package com.tutornet.socialcontent.domain;

import java.time.Instant;
import java.util.UUID;

public final class SocialContent {
    private SocialContent() {}

    public enum Status {
        ACTIVE,
        HIDDEN
    }

    public record Post(
            UUID id,
            UUID authorUserId,
            String content,
            String imageObjectKey,
            Status status,
            Instant createdAt,
            Instant updatedAt,
            long likeCount,
            long commentCount,
            boolean likedByActor) {}

    public record Comment(
            UUID id,
            UUID postId,
            UUID authorUserId,
            String content,
            Status status,
            Instant createdAt,
            Instant updatedAt) {}
}
