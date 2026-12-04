package com.tutornet.subscription.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SubscriptionDomainTest {

    private static final UUID USER = UUID.randomUUID();
    private static final Instant NOW = Instant.parse("2026-12-04T00:00:00Z");

    @Test
    void planUsesConfiguredQuotaAndSupportsLifecycleChanges() {
        var policy = new QuotaPolicy(Map.of(Plan.FREE, 2, Plan.PLUS, 10, Plan.PRO, 50));
        var subscription = Subscription.start(USER, Plan.FREE, policy, NOW);

        assertThat(subscription.remainingQuota()).isEqualTo(2);
        var upgraded = subscription.changePlan(Plan.PLUS, policy, NOW.plusSeconds(1));

        assertThat(upgraded.plan()).isEqualTo(Plan.PLUS);
        assertThat(upgraded.remainingQuota()).isEqualTo(10);
        assertThat(upgraded.quotaEpochId()).isNotEqualTo(subscription.quotaEpochId());
    }

    @Test
    void expiredSubscriptionCannotConsumeQuota() {
        var policy = new QuotaPolicy(Map.of(Plan.FREE, 1));
        var subscription = Subscription.start(USER, Plan.FREE, policy, NOW).expire(NOW.plusSeconds(1));

        assertThatThrownBy(() -> subscription.consume(UUID.randomUUID(), NOW.plusSeconds(2)))
                .isInstanceOf(SubscriptionException.class)
                .hasMessage("Subscription is not active");
    }
}
