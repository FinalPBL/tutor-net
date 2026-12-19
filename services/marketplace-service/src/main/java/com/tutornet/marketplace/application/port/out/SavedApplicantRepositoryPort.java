package com.tutornet.marketplace.application.port.out;

import com.tutornet.marketplace.domain.SavedApplicant;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface SavedApplicantRepositoryPort {

    List<SavedApplicant> findByLearnerAndOpportunity(UUID learnerUserId, UUID opportunityId, int page, int size);

    Set<UUID> findSavedOfferIds(UUID learnerUserId, Collection<UUID> offerIds);

    void save(UUID learnerUserId, UUID offerId, Instant savedAt);

    void delete(UUID learnerUserId, UUID offerId);
}
