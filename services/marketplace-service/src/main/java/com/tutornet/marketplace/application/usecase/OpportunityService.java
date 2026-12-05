package com.tutornet.marketplace.application.usecase;

import com.tutornet.marketplace.application.port.in.OpportunityServicePort;
import com.tutornet.marketplace.application.port.out.ActiveSubjectGradeValidationPort;
import com.tutornet.marketplace.application.port.out.MarketplaceEvents;
import com.tutornet.marketplace.application.port.out.MarketplaceEvents.RejectReason;
import com.tutornet.marketplace.application.port.out.OfferRepositoryPort;
import com.tutornet.marketplace.application.port.out.OpportunityRepositoryPort;
import com.tutornet.marketplace.application.port.out.QuotaEntitlementPort;
import com.tutornet.marketplace.application.port.out.QuotaCompensationRecovery;
import com.tutornet.marketplace.domain.DomainException;
import com.tutornet.marketplace.domain.OpportunityDetails;
import com.tutornet.marketplace.domain.TutorOffer;
import com.tutornet.marketplace.domain.TutoringOpportunity;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OpportunityService implements OpportunityServicePort {

    private final OpportunityRepositoryPort opportunities;
    private final OfferRepositoryPort offers;
    private final MarketplaceEvents events;
    private final Clock clock;
    private final Supplier<UUID> ids;
    private final ActiveSubjectGradeValidationPort skillValidation;
    private final QuotaEntitlementPort quota;
    private final QuotaCompensationRecovery compensation;

    public OpportunityService(
            OpportunityRepositoryPort opportunities,
            OfferRepositoryPort offers,
            MarketplaceEvents events,
            Clock clock,
            Supplier<UUID> ids,
            ActiveSubjectGradeValidationPort skillValidation) {
        this(opportunities, offers, events, clock, ids, skillValidation, QuotaEntitlementPort.noOp(), QuotaCompensationRecovery.noOp());
    }

    public OpportunityService(
            OpportunityRepositoryPort opportunities, OfferRepositoryPort offers, MarketplaceEvents events,
            Clock clock, Supplier<UUID> ids, ActiveSubjectGradeValidationPort skillValidation,
            QuotaEntitlementPort quota) {
        this(opportunities, offers, events, clock, ids, skillValidation, quota, QuotaCompensationRecovery.noOp());
    }

    @Autowired
    public OpportunityService(
            OpportunityRepositoryPort opportunities, OfferRepositoryPort offers, MarketplaceEvents events,
            Clock clock, Supplier<UUID> ids, ActiveSubjectGradeValidationPort skillValidation,
            QuotaEntitlementPort quota, QuotaCompensationRecovery compensation) {
        this.opportunities = opportunities;
        this.offers = offers;
        this.events = events;
        this.clock = clock;
        this.ids = ids;
        this.skillValidation = skillValidation;
        this.quota = quota;
        this.compensation = compensation;
    }

    @Override
    @Transactional
    public TutoringOpportunity create(UUID learnerUserId, OpportunityDetails details) {
        return create(learnerUserId, details, ids.get());
    }

    public TutoringOpportunity create(UUID learnerUserId, OpportunityDetails details, UUID quotaRequestId) {
        skillValidation.validate(details.subjectId(), details.gradeId());
        UUID opportunityId = ids.get();
        compensation.recoverForUser(learnerUserId, now());
        UUID attemptToken = compensation.prepare(learnerUserId, quotaRequestId, "MARKETPLACE_REQUEST", opportunityId, now());
        quota.consume(learnerUserId, quotaRequestId, "MARKETPLACE_REQUEST", opportunityId);
        compensation.markRemoteConsumed(learnerUserId, quotaRequestId, "MARKETPLACE_REQUEST", opportunityId, attemptToken, now());
        var saved = opportunities.save(TutoringOpportunity.open(opportunityId, learnerUserId, details, now()));
        compensation.markCommitted(learnerUserId, quotaRequestId, "MARKETPLACE_REQUEST", opportunityId, attemptToken, now());
        events.opportunitySnapshot(saved);
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public TutoringOpportunity get(UUID id) {
        return opportunities.findById(id).orElseThrow(() -> DomainException.missing("Tutoring request not found"));
    }

    @Override
    @Transactional(readOnly = true)
    public List<TutoringOpportunity> listOpen(int page, int size) {
        if (page < 0) throw DomainException.invalid("page", "page must not be negative");
        if (size < 1 || size > 50) throw DomainException.invalid("size", "size must be between 1 and 50");
        return opportunities.findOpen(page, size);
    }

    @Override
    @Transactional(readOnly = true)
    public List<TutoringOpportunity> listMine(UUID learnerUserId) {
        return opportunities.findByLearner(learnerUserId);
    }

    @Override
    @Transactional
    public TutoringOpportunity update(UUID learnerUserId, UUID id, OpportunityDetails details) {
        TutoringOpportunity opportunity = opportunities
                .findByIdForUpdate(id)
                .orElseThrow(() -> DomainException.missing("Tutoring request not found"));
        opportunity.requireOwner(learnerUserId);
        opportunity.requireOpen();
        if (details == null) throw DomainException.invalid("opportunity", "details are required");
        skillValidation.validate(details.subjectId(), details.gradeId());
        opportunity.update(learnerUserId, details, now());
        var saved = opportunities.save(opportunity);
        events.opportunitySnapshot(saved);
        return saved;
    }

    @Override
    @Transactional
    public TutoringOpportunity cancel(UUID learnerUserId, UUID id) {
        TutoringOpportunity opportunity = opportunities
                .findByIdForUpdate(id)
                .orElseThrow(() -> DomainException.missing("Tutoring request not found"));
        Instant now = now();
        opportunity.cancel(learnerUserId, now);
        for (TutorOffer offer : offers.findByOpportunity(id)) {
            if (offer.status() == TutorOffer.Status.PENDING) {
                offer.reject(now);
                offers.save(offer);
                events.offerRejected(opportunity, offer, RejectReason.REQUEST_CANCELLED);
            }
        }
        events.opportunityCancelled(opportunity);
        var saved = opportunities.save(opportunity);
        events.opportunitySnapshot(saved);
        return saved;
    }

    private Instant now() {
        return Instant.now(clock);
    }
}
