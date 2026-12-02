package com.tutornet.marketplace.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Established when a learner accepts an offer. Not a social connection. The originating opportunity
 * is reachable through {@code acceptedOfferId}.
 */
public record LearningRelationship(
        UUID id, UUID learnerUserId, UUID tutorUserId, UUID acceptedOfferId, Instant createdAt) {

    public static LearningRelationship from(UUID id, TutoringOpportunity opportunity, TutorOffer offer, Instant now) {
        return new LearningRelationship(id, opportunity.learnerUserId(), offer.tutorUserId(), offer.id(), now);
    }

    public boolean involves(UUID userId) {
        return learnerUserId.equals(userId) || tutorUserId.equals(userId);
    }
}
