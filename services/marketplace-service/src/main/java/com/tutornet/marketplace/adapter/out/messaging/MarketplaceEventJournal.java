package com.tutornet.marketplace.adapter.out.messaging;

import com.tutornet.marketplace.application.port.out.MarketplaceEvents;
import com.tutornet.marketplace.domain.LearningRelationship;
import com.tutornet.marketplace.domain.TutorOffer;
import com.tutornet.marketplace.domain.TutoringOpportunity;
import com.tutornet.marketplace.platform.messaging.EventEnvelopeFactory;
import com.tutornet.marketplace.platform.persistence.outbox.OutboxService;
import java.util.HashMap;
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

    public MarketplaceEventJournal(
            OutboxService outbox,
            EventEnvelopeFactory factory,
            @Value("${marketplace.events-topic:marketplace.events.v1}") String topic) {
        this.outbox = outbox;
        this.factory = factory;
        this.topic = topic;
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
