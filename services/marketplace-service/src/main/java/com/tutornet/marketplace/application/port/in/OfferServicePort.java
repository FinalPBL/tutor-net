package com.tutornet.marketplace.application.port.in;

import com.tutornet.marketplace.domain.LearningRelationship;
import com.tutornet.marketplace.domain.TutorOffer;
import java.util.List;
import java.util.UUID;

public interface OfferServicePort {

    TutorOffer submit(UUID tutorUserId, UUID opportunityId, String message);

    /** Offers on a request; only the learner who posted it may see them. */
    List<TutorOffer> listForOpportunity(UUID learnerUserId, UUID opportunityId, int page, int size);

    List<TutorOffer> listMine(UUID tutorUserId, int page, int size);

    /**
     * Accepts one offer in a single transaction: the offer becomes ACCEPTED, other pending offers REJECTED,
     * the request CLOSED, and a learning relationship is created.
     */
    LearningRelationship accept(UUID learnerUserId, UUID offerId);

    TutorOffer reject(UUID learnerUserId, UUID offerId);
}
