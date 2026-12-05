package com.tutornet.subscription.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tutornet.subscription.application.port.out.QuotaUsageStore;
import com.tutornet.subscription.domain.Plan;
import com.tutornet.subscription.domain.QuotaPolicy;
import com.tutornet.subscription.domain.Subscription;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.Test;

class QuotaConsumptionServiceTest {

    @Test
    void repeatedRequestIdConsumesQuotaOnlyOnce() {
        var user = UUID.randomUUID();
        var requestId = UUID.randomUUID();
        var policy = new QuotaPolicy(Map.of(Plan.FREE, 1));
        var store = new InMemoryStore(Subscription.start(user, Plan.FREE, policy, Instant.EPOCH));
        var service = new QuotaConsumptionService(store, policy);

        assertThat(service.consume(user, requestId, Instant.EPOCH.plusSeconds(1)))
                .isTrue();
        assertThat(service.consume(user, requestId, Instant.EPOCH.plusSeconds(2)))
                .isTrue();
        assertThat(store.subscription().remainingQuota()).isZero();
    }

    @Test
    void compensationIsIdempotentAndOwnedByTheAuthenticatedUser() {
        var user = UUID.randomUUID();
        var otherUser = UUID.randomUUID();
        var requestId = UUID.randomUUID();
        var policy = new QuotaPolicy(Map.of(Plan.FREE, 1));
        var store = new InMemoryStore(Subscription.start(user, Plan.FREE, policy, Instant.EPOCH));
        var service = new QuotaConsumptionService(store, policy);

        service.consume(user, requestId, Instant.EPOCH.plusSeconds(1));

        assertThat(service.compensate(user, requestId, Instant.EPOCH.plusSeconds(2)))
                .isTrue();
        assertThat(service.compensate(user, requestId, Instant.EPOCH.plusSeconds(3)))
                .isTrue();
        assertThat(store.subscription().remainingQuota()).isEqualTo(1);
        assertThatThrownBy(() -> service.compensate(otherUser, requestId, Instant.EPOCH.plusSeconds(4)))
                .isInstanceOf(IllegalStateException.class);
        assertThat(service.consume(user, requestId, Instant.EPOCH.plusSeconds(5)))
                .isFalse();
    }

    private static final class InMemoryStore implements QuotaUsageStore {
        private Subscription subscription;
        private final Map<UUID, Boolean> requests = new ConcurrentHashMap<>();
        private final Map<UUID, Boolean> compensated = new ConcurrentHashMap<>();

        private InMemoryStore(Subscription subscription) {
            this.subscription = subscription;
        }

        @Override
        public synchronized boolean consumeOnce(UUID userId, UUID requestId, Instant at, QuotaPolicy policy) {
            if (requests.putIfAbsent(requestId, Boolean.TRUE) != null) return !compensated.containsKey(requestId);
            subscription = subscription.consume(requestId, at);
            return true;
        }

        @Override
        public synchronized boolean compensateOnce(UUID userId, UUID requestId, Instant at) {
            if (!subscription.userId().equals(userId)) throw new IllegalStateException("Ownership mismatch");
            if (!requests.containsKey(requestId)) throw new IllegalStateException("Consumption not found");
            if (compensated.putIfAbsent(requestId, Boolean.TRUE) != null) return true;
            subscription = subscription.refundOne(at);
            return true;
        }

        private Subscription subscription() {
            return subscription;
        }
    }
}
