package com.tutornet.review.domain;

import java.time.Instant;
import java.util.UUID;

public record Review(
        UUID id,
        UUID learningRelationshipId,
        UUID learnerUserId,
        UUID tutorUserId,
        int rating,
        String comment,
        Status status,
        Instant createdAt,
        Instant updatedAt) {
    public enum Status {
        VISIBLE,
        HIDDEN
    }

    public Review {
        if (id == null
                || learningRelationshipId == null
                || learnerUserId == null
                || tutorUserId == null
                || status == null
                || createdAt == null
                || updatedAt == null) throw new IllegalArgumentException("Missing review fields");
        if (rating < 1 || rating > 5) throw new IllegalArgumentException("Rating must be between 1 and 5");
        if (learnerUserId.equals(tutorUserId)) throw new IllegalArgumentException("Self review is forbidden");
        if (comment != null && comment.length() > 10000)
            throw new IllegalArgumentException("Comment exceeds 10000 characters");
    }

    public Review withStatus(Status next, Instant now) {
        return new Review(
                id, learningRelationshipId, learnerUserId, tutorUserId, rating, comment, next, createdAt, now);
    }

    public Review redacted() {
        return status == Status.HIDDEN
                ? new Review(
                        id,
                        learningRelationshipId,
                        learnerUserId,
                        tutorUserId,
                        rating,
                        null,
                        status,
                        createdAt,
                        updatedAt)
                : this;
    }
}
