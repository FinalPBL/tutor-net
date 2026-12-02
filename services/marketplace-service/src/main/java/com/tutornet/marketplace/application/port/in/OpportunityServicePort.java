package com.tutornet.marketplace.application.port.in;

import com.tutornet.marketplace.domain.OpportunityDetails;
import com.tutornet.marketplace.domain.TutoringOpportunity;
import java.util.List;
import java.util.UUID;

public interface OpportunityServicePort {

    TutoringOpportunity create(UUID learnerUserId, OpportunityDetails details);

    TutoringOpportunity get(UUID id);

    /** Open requests, newest first; a null subjectId or gradeId does not filter. */
    List<TutoringOpportunity> listOpen(int page, int size, UUID subjectId, UUID gradeId);

    /** Total open requests for the same filter, for page metadata. */
    long countOpen(UUID subjectId, UUID gradeId);

    List<TutoringOpportunity> listMine(UUID learnerUserId);

    TutoringOpportunity update(UUID learnerUserId, UUID id, OpportunityDetails details);

    /** Learner withdraws an open request; its pending offers are rejected. */
    TutoringOpportunity cancel(UUID learnerUserId, UUID id);
}
