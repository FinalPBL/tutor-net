package com.tutornet.subscription.application.port.out;

import com.tutornet.subscription.domain.QuotaPolicy;
import java.time.Instant;
import java.util.UUID;

public interface QuotaUsageStore {
    boolean consumeOnce(UUID userId, UUID requestId, Instant at, QuotaPolicy policy);

    boolean compensateOnce(UUID userId, UUID requestId, Instant at);
}
