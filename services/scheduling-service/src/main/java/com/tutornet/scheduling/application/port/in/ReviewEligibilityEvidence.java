package com.tutornet.scheduling.application.port.in;

import java.util.UUID;

public record ReviewEligibilityEvidence(
        UUID learningRelationshipId, UUID learnerUserId, UUID tutorUserId, long completedSessionCount) {}
