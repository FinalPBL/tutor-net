package com.tutornet.marketplace.application.port.out;

import java.time.Instant;
import java.util.UUID;

public interface QuotaCompensationRecovery {
    UUID prepare(UUID userId, UUID requestId, String resourceType, UUID resourceId, Instant at);

    void markRemoteConsumed(
            UUID userId, UUID requestId, String resourceType, UUID resourceId, UUID attemptToken, Instant at);

    void markCommitted(
            UUID userId, UUID requestId, String resourceType, UUID resourceId, UUID attemptToken, Instant at);

    void recoverForUser(UUID userId, Instant at);

    static QuotaCompensationRecovery noOp() {
        return new QuotaCompensationRecovery() {
            public UUID prepare(UUID userId, UUID requestId, String resourceType, UUID resourceId, Instant at) {
                return UUID.randomUUID();
            }

            public void markRemoteConsumed(
                    UUID userId, UUID requestId, String resourceType, UUID resourceId, UUID attemptToken, Instant at) {}

            public void markCommitted(
                    UUID userId, UUID requestId, String resourceType, UUID resourceId, UUID attemptToken, Instant at) {}

            public void recoverForUser(UUID userId, Instant at) {}
        };
    }
}
