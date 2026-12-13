package com.tutornet.marketplace.application.port.out;

import com.tutornet.marketplace.domain.TutorOffer;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OfferRepositoryPort {

    TutorOffer save(TutorOffer offer);

    /** Only the opportunity id, without loading the offer, so the opportunity can be locked first. */
    Optional<UUID> findOpportunityIdOf(UUID offerId);

    List<TutorOffer> findByOpportunity(UUID opportunityId);

    List<TutorOffer> findByOpportunity(UUID opportunityId, int page, int size);

    List<TutorOffer> findByTutor(UUID tutorUserId, int page, int size);

    boolean existsByOpportunityAndTutor(UUID opportunityId, UUID tutorUserId);

    /** True if one user has a PENDING or ACCEPTED offer on a request posted by the other. */
    boolean existsLiveOfferBetween(UUID userA, UUID userB);
}
