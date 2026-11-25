package com.tutornet.review.application.port.out;

import java.util.UUID;

public interface ReviewEligibility {
    Evidence verify(UUID relationshipId);

    record Evidence(UUID learningRelationshipId, UUID learnerUserId, UUID tutorUserId, long completedSessionCount) {}
}
