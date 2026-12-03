package com.tutornet.profile.domain.shared;

import com.tutornet.profile.domain.shared.Values.VerificationStatus;
import java.time.Instant;
import java.util.UUID;

public record TutorVerificationDecided(UUID userId, VerificationStatus status, UUID decidedBy, Instant decidedAt) {}
