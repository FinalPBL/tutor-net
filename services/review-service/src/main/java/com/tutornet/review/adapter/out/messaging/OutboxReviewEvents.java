package com.tutornet.review.adapter.out.messaging;

import com.tutornet.review.application.port.out.ReviewEvents;
import com.tutornet.review.domain.Reputation;
import com.tutornet.review.domain.Review;
import com.tutornet.review.platform.messaging.EventEnvelopeFactory;
import com.tutornet.review.platform.persistence.outbox.OutboxService;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class OutboxReviewEvents implements ReviewEvents {
    private final OutboxService outbox;
    private final EventEnvelopeFactory envelopes;

    public OutboxReviewEvents(OutboxService outbox, EventEnvelopeFactory envelopes) {
        this.outbox = outbox;
        this.envelopes = envelopes;
    }

    public void created(Review r, Reputation reputation) {
        outbox.enqueue(
                "review.events.v1",
                r.tutorUserId().toString(),
                envelopes.create(
                        "review.created",
                        1,
                        null,
                        Map.of(
                                "reviewId",
                                r.id(),
                                "learningRelationshipId",
                                r.learningRelationshipId(),
                                "learnerUserId",
                                r.learnerUserId(),
                                "tutorUserId",
                                r.tutorUserId())));
        outbox.enqueue(
                "review.events.v1",
                r.tutorUserId().toString(),
                envelopes.create("reputation.updated", 1, null, reputation));
    }

    public void moderated(Review r) {
        outbox.enqueue(
                "review.events.v1",
                r.tutorUserId().toString(),
                envelopes.create(
                        "review.visibility-changed",
                        1,
                        null,
                        Map.of(
                                "reviewId",
                                r.id(),
                                "tutorUserId",
                                r.tutorUserId(),
                                "status",
                                r.status(),
                                "updatedAt",
                                r.updatedAt())));
    }

    @Override
    public void reputationSnapshot(UUID tutorUserId, Reputation reputation, long revision) {
        Map<String, Object> snapshot = new HashMap<>();
        snapshot.put("averageRating", reputation.averageRating());
        snapshot.put("reviewCount", reputation.reviewCount());
        outbox.enqueue(
                "search.reputation.v1",
                tutorUserId.toString(),
                envelopes.create(
                        "search.reputation.snapshot",
                        1,
                        null,
                        Map.of("id", tutorUserId, "revision", revision, "snapshot", snapshot)));
    }
}
