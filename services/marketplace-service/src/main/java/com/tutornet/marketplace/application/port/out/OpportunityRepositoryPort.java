package com.tutornet.marketplace.application.port.out;

import com.tutornet.marketplace.domain.TutoringOpportunity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OpportunityRepositoryPort {

    TutoringOpportunity save(TutoringOpportunity opportunity);

    Optional<TutoringOpportunity> findById(UUID id);

    /**
     * Loads and row-locks the opportunity until the transaction ends. Every change to an opportunity or
     * its offers takes this lock first, so concurrent offers/accepts/cancels on one request run in turn.
     */
    Optional<TutoringOpportunity> findByIdForUpdate(UUID id);

    /** Open requests, newest first; a null subjectId or gradeId does not filter. */
    List<TutoringOpportunity> findOpen(int page, int size, UUID subjectId, UUID gradeId);

    /** Number of open requests matching the same filter as {@link #findOpen}. */
    long countOpen(UUID subjectId, UUID gradeId);

    List<TutoringOpportunity> findByLearner(UUID learnerUserId);
}
