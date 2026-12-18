package com.tutornet.scheduling.application.usecase;

import static com.tutornet.scheduling.domain.SchedulingFailure.Kind.*;

import com.tutornet.scheduling.application.port.in.SchedulingOperations;
import com.tutornet.scheduling.application.port.in.ReviewEligibilityEvidence;
import com.tutornet.scheduling.application.port.out.LearningRelationshipVerifier;
import com.tutornet.scheduling.application.port.out.SchedulingActor;
import com.tutornet.scheduling.application.port.out.SchedulingEvents;
import com.tutornet.scheduling.application.port.out.SchedulingStore;
import com.tutornet.scheduling.domain.Availability;
import com.tutornet.scheduling.domain.SchedulingFailure;
import com.tutornet.scheduling.domain.Session;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

public class SchedulingUseCase implements SchedulingOperations {
    private final SchedulingStore store;
    private final LearningRelationshipVerifier relationships;
    private final SchedulingActor actors;
    private final SchedulingEvents events;
    private final Supplier<UUID> ids;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public ReviewEligibilityEvidence reviewEligibility(UUID learningRelationshipId) {
        SchedulingActor.Actor actor = requireAuthenticated();
        if (learningRelationshipId == null) throw new SchedulingFailure(INVALID, "Relationship id is required");
        List<SchedulingStore.RelationshipSessionSummary> summaries =
                store.summarizeRelationship(learningRelationshipId);
        if (summaries.isEmpty()) throw new SchedulingFailure(NOT_FOUND, "Learning relationship not found");
        if (summaries.size() != 1) throw new SchedulingFailure(CONFLICT, "Relationship participants are inconsistent");
        var summary = summaries.getFirst();
        if (!summary.learnerUserId().equals(actor.userId()))
            throw new SchedulingFailure(FORBIDDEN, "Only the relationship learner can access review eligibility");
        return new ReviewEligibilityEvidence(
                learningRelationshipId,
                summary.learnerUserId(),
                summary.tutorUserId(),
                summary.completedSessionCount());
    }

    public SchedulingUseCase(
            SchedulingStore store,
            LearningRelationshipVerifier relationships,
            SchedulingActor actors,
            SchedulingEvents events,
            Supplier<UUID> ids,
            Clock clock) {
        this.store = store;
        this.relationships = relationships;
        this.actors = actors;
        this.events = events;
        this.ids = ids;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Availability publishAvailability(Instant startsAt, Instant endsAt, ZoneId timeZone) {
        SchedulingActor.Actor actor = requireRole("TUTOR");
        try {
            Availability availability =
                    new Availability(ids.get(), actor.userId(), startsAt, endsAt, timeZone, Availability.Status.ACTIVE);
            store.insertAvailability(availability);
            events.availabilityPublished(availability);
            events.availabilitySnapshot(
                    availability.tutorUserId(),
                    store.advanceAvailabilityRevision(availability.tutorUserId()),
                    store.listAvailability(availability.tutorUserId()));
            return availability;
        } catch (IllegalArgumentException e) {
            throw new SchedulingFailure(INVALID, e.getMessage());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<Availability> listAvailability(UUID tutorUserId, int page, int size) {
        requireAuthenticated();
        if (tutorUserId == null) throw new SchedulingFailure(INVALID, "Tutor id is required");
        return store.listAvailability(tutorUserId, size, pageOffset(page, size));
    }

    @Override
    @Transactional
    public void cancelAvailability(UUID availabilityId) {
        SchedulingActor.Actor actor = requireRole("TUTOR");
        Availability availability = store.lockAvailability(availabilityId)
                .orElseThrow(() -> new SchedulingFailure(NOT_FOUND, "Availability not found"));
        if (!availability.tutorUserId().equals(actor.userId()))
            throw new SchedulingFailure(FORBIDDEN, "Only the owner can cancel availability");
        store.cancelAvailability(availabilityId);
        events.availabilitySnapshot(
                availability.tutorUserId(),
                store.advanceAvailabilityRevision(availability.tutorUserId()),
                store.listAvailability(availability.tutorUserId()));
    }

    @Override
    @Transactional
    public Session requestSession(UUID relationshipId, UUID availabilityId) {
        SchedulingActor.Actor actor = requireRole("LEARNER");
        if (relationshipId == null || availabilityId == null)
            throw new SchedulingFailure(INVALID, "Relationship and availability are required");
        LearningRelationshipVerifier.Evidence evidence = relationships.verify(relationshipId);
        if (evidence == null || !evidence.active() || !relationshipId.equals(evidence.relationshipId()))
            throw new SchedulingFailure(DEPENDENCY_UNAVAILABLE, "Learning relationship could not be verified");
        if (!actor.userId().equals(evidence.learnerUserId()))
            throw new SchedulingFailure(FORBIDDEN, "Only the relationship learner can book a session");
        Availability availability = store.findAvailability(availabilityId)
                .orElseThrow(() -> new SchedulingFailure(NOT_FOUND, "Availability not found"));
        if (availability.status() != Availability.Status.ACTIVE)
            throw new SchedulingFailure(CONFLICT, "Availability is not active");
        if (!availability.tutorUserId().equals(evidence.tutorUserId()))
            throw new SchedulingFailure(FORBIDDEN, "Availability does not belong to the relationship tutor");
        Session session = Session.requested(
                ids.get(),
                relationshipId,
                availability.id(),
                evidence.learnerUserId(),
                evidence.tutorUserId(),
                availability.startsAt(),
                availability.endsAt(),
                availability.timeZone(),
                clock.instant());
        try {
            store.insertSession(session);
        } catch (DataIntegrityViolationException e) {
            throw new SchedulingFailure(CONFLICT, "Availability is already booked");
        }
        events.sessionChanged(session);
        return session;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Session> listSessions(int page, int size) {
        SchedulingActor.Actor actor = requireAuthenticated();
        return store.listSessions(actor.userId(), size, pageOffset(page, size));
    }

    private static long pageOffset(int page, int size) {
        if (page < 0 || page > 10_000 || size < 1 || size > 50)
            throw new SchedulingFailure(INVALID, "Page must be between 0 and 10000 and size between 1 and 50");
        return (long) page * size;
    }

    @Override
    @Transactional(readOnly = true)
    public Session getSession(UUID sessionId) {
        SchedulingActor.Actor actor = requireAuthenticated();
        Session session =
                store.findSession(sessionId).orElseThrow(() -> new SchedulingFailure(NOT_FOUND, "Session not found"));
        requireParticipant(actor, session);
        return session;
    }

    @Override
    @Transactional
    public Session confirmSession(UUID sessionId) {
        SchedulingActor.Actor actor = requireRole("TUTOR");
        Session session =
                store.lockSession(sessionId).orElseThrow(() -> new SchedulingFailure(NOT_FOUND, "Session not found"));
        if (!session.tutorUserId().equals(actor.userId()))
            throw new SchedulingFailure(FORBIDDEN, "Only the tutor can confirm a session");
        try {
            Session changed = session.confirmTutor(clock.instant());
            store.updateSession(changed);
            events.sessionChanged(changed);
            return changed;
        } catch (IllegalStateException e) {
            throw new SchedulingFailure(CONFLICT, e.getMessage());
        }
    }

    @Override
    @Transactional
    public Session cancelSession(UUID sessionId, String reason) {
        SchedulingActor.Actor actor = requireAuthenticated();
        Session session =
                store.lockSession(sessionId).orElseThrow(() -> new SchedulingFailure(NOT_FOUND, "Session not found"));
        requireParticipant(actor, session);
        if (reason != null && reason.length() > 1000)
            throw new SchedulingFailure(INVALID, "Cancellation reason is too long");
        try {
            Session changed = session.cancel(actor.userId(), reason, clock.instant());
            store.updateSession(changed);
            events.sessionChanged(changed);
            return changed;
        } catch (IllegalStateException | IllegalArgumentException e) {
            throw new SchedulingFailure(CONFLICT, e.getMessage());
        }
    }

    @Override
    @Transactional
    public Session confirmCompletion(UUID sessionId, boolean completed) {
        SchedulingActor.Actor actor = requireAuthenticated();
        Session session =
                store.lockSession(sessionId).orElseThrow(() -> new SchedulingFailure(NOT_FOUND, "Session not found"));
        requireParticipant(actor, session);
        try {
            Session changed = session.confirmCompletion(actor.userId(), completed, clock.instant());
            store.updateSession(changed);
            events.sessionChanged(changed);
            return changed;
        } catch (IllegalStateException | IllegalArgumentException e) {
            throw new SchedulingFailure(CONFLICT, e.getMessage());
        }
    }

    private SchedulingActor.Actor requireAuthenticated() {
        SchedulingActor.Actor actor = actors.current();
        if (actor == null || !actor.authenticated() || actor.userId() == null)
            throw new SchedulingFailure(UNAUTHENTICATED, "Authentication required");
        return actor;
    }

    private SchedulingActor.Actor requireRole(String role) {
        SchedulingActor.Actor actor = requireAuthenticated();
        if (!actor.hasRole(role)) throw new SchedulingFailure(FORBIDDEN, role + " role required");
        return actor;
    }

    private static void requireParticipant(SchedulingActor.Actor actor, Session session) {
        if (!session.learnerUserId().equals(actor.userId())
                && !session.tutorUserId().equals(actor.userId()))
            throw new SchedulingFailure(FORBIDDEN, "Only session participants can access this session");
    }
}
