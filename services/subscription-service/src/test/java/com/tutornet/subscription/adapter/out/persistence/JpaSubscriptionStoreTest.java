package com.tutornet.subscription.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class JpaSubscriptionStoreTest {
    @Test
    void cancellationTombstoneRejectsLateConsumeForTheSameRequest() {
        var subscriptions = mock(SubscriptionSpringDataRepository.class);
        var consumptions = mock(QuotaConsumptionRepository.class);
        var account = mock(SubscriptionJpaEntity.class);
        UUID subscriptionId = UUID.randomUUID();
        UUID epoch = UUID.randomUUID();
        UUID user = UUID.randomUUID();
        UUID request = UUID.randomUUID();
        when(account.getId()).thenReturn(subscriptionId);
        when(account.getQuotaEpochId()).thenReturn(epoch);
        when(subscriptions.findLockedByUserId(user)).thenReturn(Optional.of(account));
        when(consumptions.findBySubscriptionIdAndRequestId(subscriptionId, request)).thenReturn(Optional.empty());
        when(consumptions.saveAndFlush(any(QuotaConsumptionJpaEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        var store = new JpaSubscriptionStore(subscriptions, consumptions);
        assertThat(store.compensateOnce(user, request, Instant.EPOCH)).isTrue();

        var tombstone = new java.util.concurrent.atomic.AtomicReference<QuotaConsumptionJpaEntity>();
        verify(consumptions).saveAndFlush(argThat(entity -> { tombstone.set(entity); return true; }));
        assertThat(tombstone.get().getQuotaEpochId()).isEqualTo(epoch);
        when(consumptions.saveAndFlush(any(QuotaConsumptionJpaEntity.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate request"));
        when(consumptions.findBySubscriptionIdAndRequestId(subscriptionId, request)).thenReturn(Optional.of(tombstone.get()));

        assertThat(store.consumeOnce(user, request, Instant.EPOCH.plusSeconds(1), null)).isFalse();
        verify(account, never()).consumeOne();
        verify(subscriptions, never()).save(account);
    }
}
