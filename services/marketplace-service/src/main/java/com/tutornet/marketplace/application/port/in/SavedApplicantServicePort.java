package com.tutornet.marketplace.application.port.in;

import com.tutornet.marketplace.domain.SavedApplicant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface SavedApplicantServicePort {

    List<SavedApplicant> list(UUID learnerUserId, UUID opportunityId, int page, int size);

    Set<UUID> savedOfferIds(UUID learnerUserId, UUID opportunityId, List<UUID> offerIds);

    void save(UUID learnerUserId, UUID opportunityId, UUID offerId);

    void unsave(UUID learnerUserId, UUID opportunityId, UUID offerId);
}
