package com.tutornet.marketplace.application.port.in;

import com.tutornet.marketplace.domain.OpportunityDetails;
import com.tutornet.marketplace.domain.TutoringOpportunity;
import java.util.List;
import java.util.UUID;

public interface OpportunityServicePort {

    TutoringOpportunity create(UUID learnerUserId, OpportunityDetails details);

    TutoringOpportunity get(UUID id);

    List<TutoringOpportunity> listOpen(int page, int size);

    List<TutoringOpportunity> listMine(UUID learnerUserId, int page, int size);

    TutoringOpportunity update(UUID learnerUserId, UUID id, OpportunityDetails details);

    /** Learner withdraws an open request; its pending offers are rejected. */
    TutoringOpportunity cancel(UUID learnerUserId, UUID id);
}
