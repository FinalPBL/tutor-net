package com.tutornet.scheduling.domain;

import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;

/** Explicit scheduling state machine; no payment or cancellation penalties are encoded here. */
public record Session(
        UUID id,
        UUID relationshipId,
        UUID availabilityId,
        UUID learnerUserId,
        UUID tutorUserId,
        Instant startsAt,
        Instant endsAt,
        ZoneId timeZone,
        Status status,
        boolean learnerCompleted,
        boolean tutorCompleted,
        UUID cancellationActorId,
        Instant cancelledAt,
        String cancellationReason,
        Instant createdAt,
        Instant updatedAt) {
    public enum Status {
        REQUESTED,
        CONFIRMED,
        CANCELLED,
        COMPLETED,
        DISPUTED
    }

    public Session {
        if (id == null
                || relationshipId == null
                || availabilityId == null
                || learnerUserId == null
                || tutorUserId == null
                || startsAt == null
                || endsAt == null
                || timeZone == null
                || status == null
                || createdAt == null
                || updatedAt == null) throw new IllegalArgumentException("Session fields are required");
        if (learnerUserId.equals(tutorUserId)) throw new IllegalArgumentException("Learner and tutor must differ");
        if (!endsAt.isAfter(startsAt)) throw new IllegalArgumentException("endsAt must be after startsAt");
        if (status == Status.CANCELLED && (cancellationActorId == null || cancelledAt == null))
            throw new IllegalArgumentException("Cancelled sessions require cancellation audit fields");
    }

    public static Session requested(
            UUID id,
            UUID relationshipId,
            UUID availabilityId,
            UUID learnerUserId,
            UUID tutorUserId,
            Instant startsAt,
            Instant endsAt,
            ZoneId timeZone,
            Instant now) {
        return new Session(
                id,
                relationshipId,
                availabilityId,
                learnerUserId,
                tutorUserId,
                startsAt,
                endsAt,
                timeZone,
                Status.REQUESTED,
                false,
                false,
                null,
                null,
                null,
                now,
                now);
    }

    public Session confirmTutor(Instant now) {
        if (status == Status.CONFIRMED) return this;
        if (status != Status.REQUESTED) throw new IllegalStateException("Only requested sessions can be confirmed");
        return with(Status.CONFIRMED, learnerCompleted, tutorCompleted, null, null, null, now);
    }

    public Session cancel(UUID actorId, String reason, Instant now) {
        if (actorId == null) throw new IllegalArgumentException("Cancellation actor is required");
        if (status == Status.CANCELLED) return this;
        if (status == Status.COMPLETED) throw new IllegalStateException("Completed sessions cannot be cancelled");
        return with(Status.CANCELLED, learnerCompleted, tutorCompleted, actorId, now, reason, now);
    }

    public Session confirmCompletion(UUID actorId, boolean completed, Instant now) {
        if (status != Status.CONFIRMED) throw new IllegalStateException("Only confirmed sessions can be completed");
        if (!actorId.equals(learnerUserId) && !actorId.equals(tutorUserId))
            throw new IllegalArgumentException("Only session participants can confirm completion");
        if (!completed) return with(Status.DISPUTED, learnerCompleted, tutorCompleted, null, null, null, now);
        boolean learner = learnerCompleted || actorId.equals(learnerUserId);
        boolean tutor = tutorCompleted || actorId.equals(tutorUserId);
        return with(learner && tutor ? Status.COMPLETED : Status.CONFIRMED, learner, tutor, null, null, null, now);
    }

    public boolean reviewEligible() {
        return status == Status.COMPLETED;
    }

    private Session with(
            Status next,
            boolean learner,
            boolean tutor,
            UUID cancellationActor,
            Instant cancelled,
            String reason,
            Instant now) {
        return new Session(
                id,
                relationshipId,
                availabilityId,
                learnerUserId,
                tutorUserId,
                startsAt,
                endsAt,
                timeZone,
                next,
                learner,
                tutor,
                cancellationActor,
                cancelled,
                reason,
                createdAt,
                now);
    }
}
