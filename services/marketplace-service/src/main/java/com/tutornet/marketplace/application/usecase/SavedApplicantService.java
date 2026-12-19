package com.tutornet.marketplace.application.usecase;

import com.tutornet.marketplace.application.port.in.SavedApplicantServicePort;
import com.tutornet.marketplace.application.port.out.OfferRepositoryPort;
import com.tutornet.marketplace.application.port.out.OpportunityRepositoryPort;
import com.tutornet.marketplace.application.port.out.SavedApplicantRepositoryPort;
import com.tutornet.marketplace.domain.DomainException;
import com.tutornet.marketplace.domain.SavedApplicant;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SavedApplicantService implements SavedApplicantServicePort {

    private final OpportunityRepositoryPort opportunities;
    private final OfferRepositoryPort offers;
    private final SavedApplicantRepositoryPort savedApplicants;
    private final Clock clock;

    public SavedApplicantService(
            OpportunityRepositoryPort opportunities,
            OfferRepositoryPort offers,
            SavedApplicantRepositoryPort savedApplicants,
            Clock clock) {
        this.opportunities = opportunities;
        this.offers = offers;
        this.savedApplicants = savedApplicants;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public List<SavedApplicant> list(UUID learnerUserId, UUID opportunityId, int page, int size) {
        requireOwnedOpportunity(learnerUserId, opportunityId);
        MarketplacePagination.validate(page, size);
        return savedApplicants.findByLearnerAndOpportunity(learnerUserId, opportunityId, page, size);
    }

    @Override
    @Transactional(readOnly = true)
    public Set<UUID> savedOfferIds(UUID learnerUserId, UUID opportunityId, List<UUID> offerIds) {
        requireOwnedOpportunity(learnerUserId, opportunityId);
        if (offerIds.isEmpty()) return Set.of();
        return savedApplicants.findSavedOfferIds(learnerUserId, offerIds);
    }

    @Override
    @Transactional
    public void save(UUID learnerUserId, UUID opportunityId, UUID offerId) {
        requireOwnedOpportunity(learnerUserId, opportunityId);
        requireOfferOnOpportunity(opportunityId, offerId);
        savedApplicants.save(learnerUserId, offerId, Instant.now(clock));
    }

    @Override
    @Transactional
    public void unsave(UUID learnerUserId, UUID opportunityId, UUID offerId) {
        requireOwnedOpportunity(learnerUserId, opportunityId);
        requireOfferOnOpportunity(opportunityId, offerId);
        savedApplicants.delete(learnerUserId, offerId);
    }

    private void requireOwnedOpportunity(UUID learnerUserId, UUID opportunityId) {
        opportunities
                .findById(opportunityId)
                .orElseThrow(() -> DomainException.missing("Tutoring request not found"))
                .requireOwner(learnerUserId);
    }

    private void requireOfferOnOpportunity(UUID opportunityId, UUID offerId) {
        UUID actualOpportunityId =
                offers.findOpportunityIdOf(offerId).orElseThrow(() -> DomainException.missing("Offer not found"));
        if (!opportunityId.equals(actualOpportunityId)) throw DomainException.missing("Offer not found");
    }
}
