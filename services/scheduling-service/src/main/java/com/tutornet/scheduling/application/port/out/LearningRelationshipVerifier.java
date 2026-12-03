package com.tutornet.scheduling.application.port.out;

import java.util.UUID;

/** Verifies the service-owned Marketplace relationship without importing its persistence model. */
public interface LearningRelationshipVerifier {
    Evidence verify(UUID relationshipId);

    record Evidence(UUID relationshipId, UUID learnerUserId, UUID tutorUserId, boolean active) {}
}
