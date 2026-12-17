package com.tutornet.review.application.usecase;

import static com.tutornet.review.domain.ReviewFailure.Kind.*;

import com.tutornet.review.application.port.in.ReviewOperations;
import com.tutornet.review.application.port.in.ReviewPage;
import com.tutornet.review.application.port.out.*;
import com.tutornet.review.domain.*;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.transaction.annotation.Transactional;

public class ReviewUseCase implements ReviewOperations {
    private final ReviewStore store;
    private final ReviewEligibility eligibility;
    private final ReviewActor actors;
    private final ReviewEvents events;
    private final Supplier<UUID> ids;
    private final Clock clock;

    public ReviewUseCase(
            ReviewStore store,
            ReviewEligibility eligibility,
            ReviewActor actors,
            ReviewEvents events,
            Supplier<UUID> ids,
            Clock clock) {
        this.store = store;
        this.eligibility = eligibility;
        this.actors = actors;
        this.events = events;
        this.ids = ids;
        this.clock = clock;
    }

    private ReviewActor.Actor actor() {
        var actor = actors.current();
        if (actor == null || actor.userId() == null)
            throw new ReviewFailure(UNAUTHENTICATED, "Authentication required");
        return actor;
    }

    @Override
    @Transactional
    public Review create(UUID relationshipId, int rating, String comment) {
        var actor = actor();
        if (relationshipId == null || rating < 1 || rating > 5 || (comment != null && comment.length() > 10000))
            throw new ReviewFailure(INVALID, "Relationship, rating 1–5 and comment up to 10000 characters required");
        var evidence = eligibility.verify(relationshipId);
        if (evidence == null
                || !relationshipId.equals(evidence.learningRelationshipId())
                || evidence.learnerUserId() == null
                || evidence.tutorUserId() == null
                || evidence.completedSessionCount() < 0)
            throw new ReviewFailure(DEPENDENCY_UNAVAILABLE, "Eligibility evidence is invalid");
        if (!actor.userId().equals(evidence.learnerUserId())
                || evidence.completedSessionCount() == 0
                || actor.userId().equals(evidence.tutorUserId()))
            throw new ReviewFailure(FORBIDDEN, "Only the relationship learner with a completed session can review");
        var now = clock.instant();
        var review = new Review(
                ids.get(),
                relationshipId,
                actor.userId(),
                evidence.tutorUserId(),
                rating,
                comment,
                Review.Status.VISIBLE,
                now,
                now);
        var reputation = store.insertAndSummarize(review);
        events.created(review, reputation);
        events.reputationSnapshot(
                review.tutorUserId(), reputation, store.advanceReputationRevision(review.tutorUserId()));
        return review;
    }

    @Override
    @Transactional
    public Review moderate(UUID reviewId, Review.Status status) {
        if (!actor().admin()) throw new ReviewFailure(FORBIDDEN, "Administrator required");
        if (status == null) throw new ReviewFailure(INVALID, "Status required");
        var review = store.lock(reviewId).orElseThrow(() -> new ReviewFailure(NOT_FOUND, "Review not found"));
        if (review.status() == status) return review.redacted();
        var changed = review.withStatus(status, clock.instant());
        store.setStatus(changed);
        events.moderated(changed);
        return changed.redacted();
    }

    @Override
    @Transactional(readOnly = true)
    public Review get(UUID id) {
        actor();
        return store.find(id)
                .orElseThrow(() -> new ReviewFailure(NOT_FOUND, "Review not found"))
                .redacted();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Review> list(UUID tutorId, int page, int size) {
        actor();
        if (tutorId == null || page < 0 || page > 1000000 || size < 1 || size > 100)
            throw new ReviewFailure(INVALID, "Invalid pagination");
        return store.list(tutorId, page, size).stream().map(Review::redacted).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ReviewPage listPage(UUID tutorId, int page, int size) {
        actor();
        if (tutorId == null || page < 0 || page > 1000000 || size < 1 || size > 100)
            throw new ReviewFailure(INVALID, "Invalid pagination");
        var rows = store.listPage(tutorId, page, size);
        boolean hasNext = rows.size() > size;
        var items = rows.stream().limit(size).map(Review::redacted).toList();
        return new ReviewPage(items, page, size, hasNext);
    }

    @Override
    @Transactional(readOnly = true)
    public Reputation reputation(UUID tutorId) {
        actor();
        return store.reputation(tutorId).orElse(new Reputation(tutorId, null, 0, null));
    }
}
