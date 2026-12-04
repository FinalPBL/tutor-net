package com.tutornet.marketplace.application.port.out;

import java.time.Instant;
import java.util.UUID;

public interface QuotaCompensationRecovery {
    void record(UUID userId, UUID requestId, String resourceType, UUID resourceId, Instant at);

    void recoverForUser(UUID userId, Instant at);

    static QuotaCompensationRecovery noOp() {
        return new QuotaCompensationRecovery() {
            public void record(UUID userId, UUID requestId, String resourceType, UUID resourceId, Instant at) {}
            public void recoverForUser(UUID userId, Instant at) {}
        };
    }
}
