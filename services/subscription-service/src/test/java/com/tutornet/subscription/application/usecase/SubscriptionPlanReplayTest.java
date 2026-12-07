package com.tutornet.subscription.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.tutornet.subscription.application.port.out.SubscriptionStore;
import com.tutornet.subscription.domain.Plan;
import com.tutornet.subscription.domain.QuotaPolicy;
import com.tutornet.subscription.domain.Subscription;
import com.tutornet.subscription.domain.SubscriptionException;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SubscriptionPlanReplayTest {
    private static final Instant START = Instant.EPOCH;
    private static final Instant REPLAY = START.plusSeconds(2);
    private static final QuotaPolicy POLICY = new QuotaPolicy(Map.of(Plan.PLUS, 1));

    private final UUID user = UUID.randomUUID();
    private final SubscriptionStore store = mock(SubscriptionStore.class);
    private final SubscriptionLifecycleService service = new SubscriptionLifecycleService(store, POLICY);

    @Test
    void repeatedPlanPreservesConsumedQuotaAndEpochWithoutSaving() {
        var current = Subscription.start(user, Plan.PLUS, POLICY, START)
                .consume(UUID.randomUUID(), START.plusSeconds(1));
        when(store.findByUserId(user)).thenReturn(current);

        var replay = service.changePlan(user, Plan.PLUS, REPLAY);

        assertThat(replay.remainingQuota()).isZero();
        assertThat(replay.quotaEpochId()).isEqualTo(current.quotaEpochId());
        assertThat(replay.updatedAt()).isEqualTo(current.updatedAt());
        verify(store, never()).save(any());
    }

    @Test
    void repeatedPlanStillRejectsExpiredSubscription() {
        var expired = Subscription.start(user, Plan.PLUS, POLICY, START).expire(START.plusSeconds(1));
        when(store.findByUserId(user)).thenReturn(expired);

        assertThatThrownBy(() -> service.changePlan(user, Plan.PLUS, REPLAY))
                .isInstanceOf(SubscriptionException.class)
                .hasMessage("Subscription is not active");
        verify(store, never()).save(any());
    }
}
