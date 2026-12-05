package com.tutornet.marketplace.adapter.out.messaging;

import com.tutornet.marketplace.application.port.out.MarketplaceEvents;
import com.tutornet.marketplace.domain.LearningRelationship;
import com.tutornet.marketplace.domain.TutorOffer;
import com.tutornet.marketplace.domain.TutoringOpportunity;
import com.tutornet.marketplace.adapter.out.persistence.entity.SearchOpportunityRevisionJpaEntity;
import com.tutornet.marketplace.adapter.out.persistence.repository.SearchOpportunityRevisionRepository;
import com.tutornet.marketplace.platform.messaging.EventEnvelopeFactory;
import com.tutornet.marketplace.platform.persistence.outbox.OutboxService;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Writes events to the outbox (same pattern as profile-service's ProfileEventJournal). Keyed by opportunity id so
 * all events of one tutoring request stay in order. Payloads carry both user ids so consumers such as
 * Notification know who to tell without calling back. Contract: contracts/events/marketplace-service/.
 */
@Component
public class MarketplaceEventJournal implements MarketplaceEvents {
    private final OutboxService outbox;
    private final EventEnvelopeFactory factory;
    private final String topic;
    private final SearchOpportunityRevisionRepository revisions;

    public MarketplaceEventJournal(
            OutboxService outbox,
            EventEnvelopeFactory factory,
            @Value("${marketplace.events-topic:marketplace.events.v1}") String topic,
            SearchOpportunityRevisionRepository revisions) {
        this.outbox = outbox;
        this.factory = factory;
        this.topic = topic;
        this.revisions = revisions;
    }

    @Override
    public void offerCreated(TutoringOpportunity opportunity, TutorOffer offer) {
        append("marketplace.offer.created", opportunity, offerPayload(opportunity, offer));
    }

    @Override
    public void offerAccepted(TutoringOpportunity opportunity, TutorOffer offer, LearningRelationship relationship) {
        var payload = offerPayload(opportunity, offer);
        payload.put("relationshipId", relationship.id());
        append("marketplace.offer.accepted", opportunity, payload);
    }

    @Override
    public void offerRejected(TutoringOpportunity opportunity, TutorOffer offer, RejectReason reason) {
        var payload = offerPayload(opportunity, offer);
        payload.put("reason", reason.name());
        append("marketplace.offer.rejected", opportunity, payload);
    }

    @Override
    public void opportunityCancelled(TutoringOpportunity opportunity) {
        append(
                "marketplace.opportunity.cancelled",
                opportunity,
                Map.of("opportunityId", opportunity.id(), "learnerUserId", opportunity.learnerUserId()));
    }

    @Override
    public void opportunitySnapshot(TutoringOpportunity opportunity) {
        var revision = revisions.findForUpdateByOpportunityId(opportunity.id())
                .orElseGet(() -> new SearchOpportunityRevisionJpaEntity(opportunity.id()));
        long next = revision.nextRevision();
        revisions.saveAndFlush(revision);
        outbox.enqueue(
                "search.opportunity.v1",
                opportunity.id().toString(),
                factory.create("search.opportunity.snapshot", 1, null, Map.of(
                        "id", opportunity.id(),
                        "revision", next,
                        "snapshot", snapshot(opportunity))));
    }

    private static Map<String, Object> snapshot(TutoringOpportunity opportunity) {
        if (opportunity.status() != TutoringOpportunity.Status.OPEN) {
            return Map.of("status", "DELETED");
        }
        var details = opportunity.details();
        List<String> modes = switch (details.teachingMode()) {
            case ONLINE -> List.of("ONLINE");
            case OFFLINE -> List.of("OFFLINE");
            case BOTH -> List.of("ONLINE", "OFFLINE");
        };
        var snapshot = new HashMap<String, Object>();
        snapshot.put("status", "OPEN");
        snapshot.put("title", details.title());
        snapshot.put("subjectId", details.subjectId());
        snapshot.put("gradeId", details.gradeId());
        snapshot.put("areaIds", List.of());
        snapshot.put("modes", modes);
        snapshot.put("budget", null);
        snapshot.put("preferredWindows", List.of());
        snapshot.put("createdAt", opportunity.createdAt());
        snapshot.put("expiresAt", null);
        return snapshot;
    }

    private static Map<String, Object> offerPayload(TutoringOpportunity opportunity, TutorOffer offer) {
        return new HashMap<>(Map.of(
                "opportunityId", opportunity.id(),
                "offerId", offer.id(),
                "learnerUserId", opportunity.learnerUserId(),
                "tutorUserId", offer.tutorUserId()));
    }

    private void append(String eventType, TutoringOpportunity opportunity, Map<String, Object> payload) {
        outbox.enqueue(topic, opportunity.id().toString(), factory.create(eventType, 1, null, payload));
    }
}
