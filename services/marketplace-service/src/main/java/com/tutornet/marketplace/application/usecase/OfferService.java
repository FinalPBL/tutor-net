package com.tutornet.marketplace.application.usecase;

import com.tutornet.marketplace.application.port.in.OfferServicePort;
import com.tutornet.marketplace.application.port.out.MarketplaceEvents;
import com.tutornet.marketplace.application.port.out.MarketplaceEvents.RejectReason;
import com.tutornet.marketplace.application.port.out.OfferRepositoryPort;
import com.tutornet.marketplace.application.port.out.OpportunityRepositoryPort;
import com.tutornet.marketplace.application.port.out.QuotaCompensationRecovery;
import com.tutornet.marketplace.application.port.out.QuotaEntitlementPort;
import com.tutornet.marketplace.application.port.out.RelationshipRepositoryPort;
import com.tutornet.marketplace.domain.DomainException;
import com.tutornet.marketplace.domain.LearningRelationship;
import com.tutornet.marketplace.domain.TutorOffer;
import com.tutornet.marketplace.domain.TutoringOpportunity;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OfferService implements OfferServicePort {

    private final OpportunityRepositoryPort opportunities;
    private final OfferRepositoryPort offers;
    private final RelationshipRepositoryPort relationships;
    private final MarketplaceEvents events;
    private final Clock clock;
    private final Supplier<UUID> ids;
    private final QuotaEntitlementPort quota;
    private final QuotaCompensationRecovery compensation;

    public OfferService(
            OpportunityRepositoryPort opportunities,
            OfferRepositoryPort offers,
            RelationshipRepositoryPort relationships,
            MarketplaceEvents events,
            Clock clock,
            Supplier<UUID> ids) {
        this(
                opportunities,
                offers,
                relationships,
                events,
                clock,
                ids,
                QuotaEntitlementPort.noOp(),
                QuotaCompensationRecovery.noOp());
    }

    public OfferService(
            OpportunityRepositoryPort opportunities,
            OfferRepositoryPort offers,
            RelationshipRepositoryPort relationships,
            MarketplaceEvents events,
            Clock clock,
            Supplier<UUID> ids,
            QuotaEntitlementPort quota) {
        this(opportunities, offers, relationships, events, clock, ids, quota, QuotaCompensationRecovery.noOp());
    }

    @Autowired
    public OfferService(
            OpportunityRepositoryPort opportunities,
            OfferRepositoryPort offers,
            RelationshipRepositoryPort relationships,
            MarketplaceEvents events,
            Clock clock,
            Supplier<UUID> ids,
            QuotaEntitlementPort quota,
            QuotaCompensationRecovery compensation) {
        this.opportunities = opportunities;
        this.offers = offers;
        this.relationships = relationships;
        this.events = events;
        this.clock = clock;
        this.ids = ids;
        this.quota = quota;
        this.compensation = compensation;
    }

    @Override
    @Transactional
    public TutorOffer submit(UUID tutorUserId, UUID opportunityId, String message) {
        TutoringOpportunity opportunity = lockOpportunity(opportunityId);
        if (offers.existsByOpportunityAndTutor(opportunityId, tutorUserId)) {
            throw DomainException.duplicate("You have already applied to this tutoring request");
        }
        UUID offerId = ids.get();
        compensation.recoverForUser(tutorUserId, now());
        compensation.prepare(tutorUserId, offerId, "MARKETPLACE_OFFER", offerId, now());
        quota.consume(tutorUserId, offerId, "MARKETPLACE_OFFER", offerId);
        compensation.markRemoteConsumed(tutorUserId, offerId, "MARKETPLACE_OFFER", offerId, now());
        TutorOffer offer;
        offer = offers.save(TutorOffer.submit(offerId, opportunity, tutorUserId, message, now()));
        compensation.markCommitted(tutorUserId, offerId, "MARKETPLACE_OFFER", offerId, now());
        events.offerCreated(opportunity, offer);
        return offer;
    }

    @Override
    @Transactional(readOnly = true)
    public List<TutorOffer> listForOpportunity(UUID learnerUserId, UUID opportunityId, int page, int size) {
        opportunities
                .findById(opportunityId)
                .orElseThrow(() -> DomainException.missing("Tutoring request not found"))
                .requireOwner(learnerUserId);
        MarketplacePagination.validate(page, size);
        return offers.findByOpportunity(opportunityId, page, size);
    }

    @Override
    @Transactional(readOnly = true)
    public List<TutorOffer> listMine(UUID tutorUserId, int page, int size) {
        MarketplacePagination.validate(page, size);
        return offers.findByTutor(tutorUserId, page, size);
    }

    @Override
    @Transactional
    public LearningRelationship accept(UUID learnerUserId, UUID offerId) {
        TutoringOpportunity opportunity = lockOpportunityOf(offerId);
        opportunity.requireOwner(learnerUserId);
        List<TutorOffer> all = offers.findByOpportunity(opportunity.id());
        TutorOffer chosen = find(all, offerId);
        Instant now = now();

        chosen.accept(now);
        offers.save(chosen);
        for (TutorOffer other : all) {
            if (other != chosen && other.status() == TutorOffer.Status.PENDING) {
                other.reject(now);
                offers.save(other);
                events.offerRejected(opportunity, other, RejectReason.OTHER_OFFER_ACCEPTED);
            }
        }
        opportunity.close(now);
        opportunities.save(opportunity);
        LearningRelationship relationship =
                relationships.save(LearningRelationship.from(ids.get(), opportunity, chosen, now));
        events.offerAccepted(opportunity, chosen, relationship);
        return relationship;
    }

    @Override
    @Transactional
    public TutorOffer reject(UUID learnerUserId, UUID offerId) {
        TutoringOpportunity opportunity = lockOpportunityOf(offerId);
        opportunity.requireOwner(learnerUserId);
        TutorOffer offer = find(offers.findByOpportunity(opportunity.id()), offerId);
        offer.reject(now());
        events.offerRejected(opportunity, offer, RejectReason.REJECTED_BY_LEARNER);
        return offers.save(offer);
    }

    // Lock the opportunity before reading its offers, so the offers seen are the committed ones.
    private TutoringOpportunity lockOpportunityOf(UUID offerId) {
        UUID opportunityId =
                offers.findOpportunityIdOf(offerId).orElseThrow(() -> DomainException.missing("Offer not found"));
        return lockOpportunity(opportunityId);
    }

    private TutoringOpportunity lockOpportunity(UUID opportunityId) {
        return opportunities
                .findByIdForUpdate(opportunityId)
                .orElseThrow(() -> DomainException.missing("Tutoring request not found"));
    }

    private static TutorOffer find(List<TutorOffer> all, UUID offerId) {
        return all.stream()
                .filter(offer -> offer.id().equals(offerId))
                .findFirst()
                .orElseThrow(() -> DomainException.missing("Offer not found"));
    }

    private Instant now() {
        return Instant.now(clock);
    }
}
