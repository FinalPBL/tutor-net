package com.tutornet.review.application.port.out;

import java.time.Instant;
import java.util.UUID;

public interface CompletedSessionProjection {
    void recordCompletedSession(
            UUID sessionId,
            UUID relationshipId,
            UUID learnerId,
            UUID tutorId,
            Instant completedAt,
            int eventVersion);
}
