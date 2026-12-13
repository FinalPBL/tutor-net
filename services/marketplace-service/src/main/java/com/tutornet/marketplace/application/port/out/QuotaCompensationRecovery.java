package com.tutornet.marketplace.application.port.out;

import java.time.Instant;
import java.util.UUID;

public interface QuotaCompensationRecovery {
    void prepare(UUID userId, UUID requestId, String resourceType, UUID resourceId, Instant at);

    void markRemoteConsumed(UUID userId, UUID requestId, String resourceType, UUID resourceId, Instant at);

    void markCommitted(UUID userId, UUID requestId, String resourceType, UUID resourceId, Instant at);

    void recoverForUser(UUID userId, Instant at);

    static QuotaCompensationRecovery noOp() {
        return new QuotaCompensationRecovery() {
            public void prepare(UUID userId, UUID requestId, String resourceType, UUID resourceId, Instant at) {}

            public void markRemoteConsumed(
                    UUID userId, UUID requestId, String resourceType, UUID resourceId, Instant at) {}

            public void markCommitted(UUID userId, UUID requestId, String resourceType, UUID resourceId, Instant at) {}

            public void recoverForUser(UUID userId, Instant at) {}
        };
    }
}
