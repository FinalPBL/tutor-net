package com.tutornet.subscription.application.usecase;

import com.tutornet.subscription.application.port.out.QuotaUsageStore;
import com.tutornet.subscription.domain.QuotaPolicy;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public final class QuotaConsumptionService {
    private final QuotaUsageStore store;
    private final QuotaPolicy policy;

    public QuotaConsumptionService(QuotaUsageStore store, QuotaPolicy policy) {
        this.store = store;
        this.policy = policy;
    }

    public boolean consume(UUID userId, UUID requestId, Instant at) {
        return store.consumeOnce(userId, requestId, at, policy);
    }

    public boolean compensate(UUID userId, UUID requestId, Instant at) {
        return store.compensateOnce(userId, requestId, at);
    }
}
