package com.tutornet.marketplace.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * A tutor's application to an opportunity. Lifecycle: PENDING -> ACCEPTED or PENDING -> REJECTED.
 */
public class TutorOffer {

    public enum Status {
        PENDING,
        ACCEPTED,
        REJECTED
    }

    /** Upper bound for an offer's cover message. */
    public static final int MESSAGE_MAX = 1000;

    private final UUID id;
    private final UUID opportunityId;
    private final UUID tutorUserId;
    private final String message;
    private Status status;
    private final Instant createdAt;
    private Instant updatedAt;

    public TutorOffer(
            UUID id,
            UUID opportunityId,
            UUID tutorUserId,
            String message,
            Status status,
            Instant createdAt,
            Instant updatedAt) {
        if (id == null || opportunityId == null || tutorUserId == null || status == null) {
            throw new IllegalArgumentException("id, opportunityId, tutorUserId and status are required");
        }
        this.id = id;
        this.opportunityId = opportunityId;
        this.tutorUserId = tutorUserId;
        this.message = message;
        this.status = status;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    /** Only open requests take offers, and a learner cannot apply to their own request. */
    public static TutorOffer submit(
            UUID id, TutoringOpportunity opportunity, UUID tutorUserId, String message, Instant now) {
        opportunity.requireOpen();
        if (opportunity.learnerUserId().equals(tutorUserId)) {
            throw DomainException.forbidden("You cannot apply to your own tutoring request");
        }
        String text = message == null || message.isBlank() ? null : message.trim();
        if (text != null && text.length() > MESSAGE_MAX) {
            throw DomainException.invalid("message", "message must be at most " + MESSAGE_MAX + " characters");
        }
        return new TutorOffer(id, opportunity.id(), tutorUserId, text, Status.PENDING, now, now);
    }

    public void accept(Instant now) {
        requirePending();
        status = Status.ACCEPTED;
        updatedAt = now;
    }

    public void reject(Instant now) {
        requirePending();
        status = Status.REJECTED;
        updatedAt = now;
    }

    private void requirePending() {
        if (status != Status.PENDING) throw DomainException.state("Offer is " + status);
    }

    public UUID id() {
        return id;
    }

    public UUID opportunityId() {
        return opportunityId;
    }

    public UUID tutorUserId() {
        return tutorUserId;
    }

    public String message() {
        return message;
    }

    public Status status() {
        return status;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }
}
