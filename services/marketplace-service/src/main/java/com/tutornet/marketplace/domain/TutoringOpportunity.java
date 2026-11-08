package com.tutornet.marketplace.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * A learner's tutoring request ("Tutor Request" in the UI). Lifecycle: OPEN -> CLOSED (an offer was
 * accepted) or OPEN -> CANCELLED (the learner withdrew it).
 */
public class TutoringOpportunity {

    public enum Status {
        OPEN,
        CLOSED,
        CANCELLED
    }

    private final UUID id;
    private final UUID learnerUserId;
    private OpportunityDetails details;
    private Status status;
    private final Instant createdAt;
    private Instant updatedAt;

    public TutoringOpportunity(
            UUID id,
            UUID learnerUserId,
            OpportunityDetails details,
            Status status,
            Instant createdAt,
            Instant updatedAt) {
        if (id == null || learnerUserId == null || details == null || status == null) {
            throw new IllegalArgumentException("id, learnerUserId, details and status are required");
        }
        this.id = id;
        this.learnerUserId = learnerUserId;
        this.details = details;
        this.status = status;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public static TutoringOpportunity open(UUID id, UUID learnerUserId, OpportunityDetails details, Instant now) {
        return new TutoringOpportunity(id, learnerUserId, details, Status.OPEN, now, now);
    }

    public void requireOwner(UUID userId) {
        if (!learnerUserId.equals(userId)) {
            throw DomainException.forbidden("Only the learner who posted this request can do that");
        }
    }

    public void requireOpen() {
        if (status != Status.OPEN) throw DomainException.state("Tutoring request is " + status);
    }

    /** Called when an offer is accepted. */
    public void close(Instant now) {
        requireOpen();
        status = Status.CLOSED;
        updatedAt = now;
    }

    public void cancel(UUID userId, Instant now) {
        requireOwner(userId);
        requireOpen();
        status = Status.CANCELLED;
        updatedAt = now;
    }

    public void update(UUID userId, OpportunityDetails replacement, Instant now) {
        requireOwner(userId);
        requireOpen();
        if (replacement == null) throw DomainException.invalid("opportunity", "details are required");
        details = replacement;
        updatedAt = now;
    }

    public UUID id() {
        return id;
    }

    public UUID learnerUserId() {
        return learnerUserId;
    }

    public OpportunityDetails details() {
        return details;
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
