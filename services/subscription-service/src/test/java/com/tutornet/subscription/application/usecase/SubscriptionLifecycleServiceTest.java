package com.tutornet.subscription.application.usecase;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tutornet.subscription.application.port.out.SubscriptionStore;
import com.tutornet.subscription.domain.Plan;
import com.tutornet.subscription.domain.QuotaPolicy;
import com.tutornet.subscription.domain.Subscription;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SubscriptionLifecycleServiceTest {
    @Test
    void missingPlanQuotaIsExplicitlyUnconfigured() {
        var user = UUID.randomUUID();
        var store = new InMemoryStore(
                Subscription.start(user, Plan.FREE, new QuotaPolicy(Map.of(Plan.FREE, 1)), Instant.EPOCH));
        var service = new SubscriptionLifecycleService(store, new QuotaPolicy(Map.of(Plan.FREE, 1)));

        assertThatThrownBy(() -> service.changePlan(user, Plan.PLUS, Instant.EPOCH.plusSeconds(1)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Quota is not configured for plan PLUS");
    }

    private static final class InMemoryStore implements SubscriptionStore {
        private Subscription subscription;

        private InMemoryStore(Subscription subscription) {
            this.subscription = subscription;
        }

        @Override
        public Subscription findByUserId(UUID userId) {
            return subscription;
        }

        @Override
        public void save(Subscription next) {
            subscription = next;
        }
    }
}
