package com.tutornet.marketplace.application.usecase;

import com.tutornet.marketplace.application.port.in.OpportunityServicePort;
import com.tutornet.marketplace.application.port.out.ActiveSubjectGradeValidationPort;
import com.tutornet.marketplace.application.port.out.MarketplaceEvents;
import com.tutornet.marketplace.application.port.out.MarketplaceEvents.RejectReason;
import com.tutornet.marketplace.application.port.out.OfferRepositoryPort;
import com.tutornet.marketplace.application.port.out.OpportunityRepositoryPort;
import com.tutornet.marketplace.domain.DomainException;
import com.tutornet.marketplace.domain.OpportunityDetails;
import com.tutornet.marketplace.domain.TutorOffer;
import com.tutornet.marketplace.domain.TutoringOpportunity;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

/**
 * create() and update() call Skill (a network call) with no transaction open, so a slow or unavailable Skill never
 * holds a database connection or the opportunity's row lock. The writes then run in short explicit transactions
 * ({@code tx}); a self-call to a @Transactional method would bypass the Spring proxy.
 */
@Service
public class OpportunityService implements OpportunityServicePort {

    private static final ZoneId LEARNER_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final OpportunityRepositoryPort opportunities;
    private final OfferRepositoryPort offers;
    private final MarketplaceEvents events;
    private final Clock clock;
    private final Supplier<UUID> ids;
    private final ActiveSubjectGradeValidationPort skillValidation;
    private final TransactionOperations tx;

    public OpportunityService(
            OpportunityRepositoryPort opportunities,
            OfferRepositoryPort offers,
            MarketplaceEvents events,
            Clock clock,
            Supplier<UUID> ids,
            ActiveSubjectGradeValidationPort skillValidation,
            TransactionOperations tx) {
        this.opportunities = opportunities;
        this.offers = offers;
        this.events = events;
        this.clock = clock;
        this.ids = ids;
        this.skillValidation = skillValidation;
        this.tx = tx;
    }

    @Override
    public TutoringOpportunity create(UUID learnerUserId, OpportunityDetails details) {
        details.requireSubmittable();
        requireNotPast(details.expectedStartDate());
        skillValidation.validate(details.subjectId(), details.gradeId());
        return tx.execute(status -> {
            TutoringOpportunity saved =
                    opportunities.save(TutoringOpportunity.open(ids.get(), learnerUserId, details, now()));
            events.opportunityCreated(saved); // outbox row, same transaction as the insert
            return saved;
        });
    }

    @Override
    @Transactional(readOnly = true)
    public TutoringOpportunity get(UUID id) {
        return opportunities.findById(id).orElseThrow(() -> DomainException.missing("Tutoring request not found"));
    }

    @Override
    @Transactional(readOnly = true)
    public List<TutoringOpportunity> listOpen(int page, int size, UUID subjectId, UUID gradeId) {
        if (page < 0) throw DomainException.invalid("page", "page must not be negative");
        if (size < 1 || size > 50) throw DomainException.invalid("size", "size must be between 1 and 50");
        return opportunities.findOpen(page, size, subjectId, gradeId);
    }

    @Override
    @Transactional(readOnly = true)
    public long countOpen(UUID subjectId, UUID gradeId) {
        return opportunities.countOpen(subjectId, gradeId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<TutoringOpportunity> listMine(UUID learnerUserId) {
        return opportunities.findByLearner(learnerUserId);
    }

    @Override
    public TutoringOpportunity update(UUID learnerUserId, UUID id, OpportunityDetails details) {
        // 1. Cheap checks first, unlocked, so errors keep their order: 404, 403, 409, then 422.
        TutoringOpportunity current = tx.execute(status -> {
            TutoringOpportunity found =
                    opportunities.findById(id).orElseThrow(() -> DomainException.missing("Tutoring request not found"));
            found.requireOwner(learnerUserId);
            found.requireOpen();
            return found;
        });
        if (details == null) throw DomainException.invalid("opportunity", "details are required");
        details.requireSubmittable();
        // PUT sends the stored date back unchanged; only a newly chosen date must not be in the past.
        if (!Objects.equals(details.expectedStartDate(), current.details().expectedStartDate())) {
            requireNotPast(details.expectedStartDate());
        }
        // 2. Remote check with no transaction, lock or connection held.
        skillValidation.validate(details.subjectId(), details.gradeId());
        // 3. Short locked write. Re-check: the request may have been cancelled or closed during step 2.
        return tx.execute(status -> {
            TutoringOpportunity opportunity = opportunities
                    .findByIdForUpdate(id)
                    .orElseThrow(() -> DomainException.missing("Tutoring request not found"));
            opportunity.requireOwner(learnerUserId);
            opportunity.requireOpen();
            opportunity.update(learnerUserId, details, now());
            TutoringOpportunity saved = opportunities.save(opportunity);
            events.opportunityUpdated(saved);
            return saved;
        });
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
        return opportunities.save(opportunity);
    }

    private Instant now() {
        return Instant.now(clock);
    }

    /** "Today" is the learners' calendar day in Vietnam, not the UTC day. */
    private void requireNotPast(LocalDate date) {
        if (date != null && date.isBefore(LocalDate.ofInstant(clock.instant(), LEARNER_ZONE))) {
            throw DomainException.invalid("expectedStartDate", "expectedStartDate must not be in the past");
        }
    }
}
