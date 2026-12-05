package com.tutornet.marketplace.application.port.out;

import com.tutornet.marketplace.domain.LearningRelationship;
import com.tutornet.marketplace.domain.TutorOffer;
import com.tutornet.marketplace.domain.TutoringOpportunity;

/** Integration events, recorded in the same transaction as the change they describe. */
public interface MarketplaceEvents {

    enum RejectReason {
        REJECTED_BY_LEARNER,
        OTHER_OFFER_ACCEPTED,
        REQUEST_CANCELLED
    }

    void offerCreated(TutoringOpportunity opportunity, TutorOffer offer);

    void offerAccepted(TutoringOpportunity opportunity, TutorOffer offer, LearningRelationship relationship);

    void offerRejected(TutoringOpportunity opportunity, TutorOffer offer, RejectReason reason);

    void opportunityCancelled(TutoringOpportunity opportunity);

    /** Publishes the versioned Search snapshot in the same transaction as the owner change. */
    default void opportunitySnapshot(TutoringOpportunity opportunity) {}
}
