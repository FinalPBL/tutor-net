package com.tutornet.socialcontent.platform.persistence.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OutboxPersistenceServiceTest {
    @Mock
    private OutboxEventRepository repository;

    private final Instant now = Instant.parse("2026-09-10T12:00:00Z");
    private OutboxPersistenceService service;

    @BeforeEach
    void setUp() {
        service = new OutboxPersistenceService(repository, Clock.fixed(now, ZoneId.of("UTC")));
    }

    @Test
    void claimBatchCreatesTokenAndLeaseForEachClaim() {
        OutboxEventJpaEntity event = event(5);
        when(repository.findClaimableEvents(now, 10)).thenReturn(List.of(event));
        when(repository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        List<OutboxEventJpaEntity> claimed = service.claimBatch(10, Duration.ofMinutes(2));

        assertThat(claimed).containsExactly(event);
        assertThat(event.getStatus()).isEqualTo(OutboxStatus.PROCESSING);
        assertThat(event.getClaimToken()).isNotNull();
        assertThat(event.getLeaseUntil()).isEqualTo(now.plus(Duration.ofMinutes(2)));
        assertThat(event.getAttempts()).isEqualTo(1);
        assertThat(event.getNextAttemptAt()).isNull();
    }

    @Test
    void nonPositiveBatchOrLeaseDoesNotClaim() {
        assertThat(service.claimBatch(0, Duration.ofMinutes(1))).isEmpty();
        assertThat(service.claimBatch(1, Duration.ZERO)).isEmpty();
        verify(repository, never()).findClaimableEvents(any(), anyInt());
    }

    @Test
    void markPublishedUsesClaimTokenAsFence() {
        UUID id = UUID.randomUUID();
        UUID token = UUID.randomUUID();
        when(repository.markPublishedIfClaimed(id, token, OutboxStatus.PUBLISHED, now))
                .thenReturn(1);

        assertThat(service.markPublished(id, token)).isTrue();
        verify(repository).markPublishedIfClaimed(id, token, OutboxStatus.PUBLISHED, now);
    }

    @Test
    void staleClaimCannotBeMarkedPublished() {
        UUID id = UUID.randomUUID();
        UUID staleToken = UUID.randomUUID();
        when(repository.markPublishedIfClaimed(id, staleToken, OutboxStatus.PUBLISHED, now))
                .thenReturn(0);

        assertThat(service.markPublished(id, staleToken)).isFalse();
    }

    @Test
    void retryableFailureUsesClaimTokenAndBackoff() {
        OutboxEventJpaEntity event = event(3);
        UUID id = event.getId();
        UUID token = UUID.randomUUID();
        event.setStatus(OutboxStatus.PROCESSING);
        event.setClaimToken(token);
        event.setAttempts(2);
        when(repository.findById(id)).thenReturn(Optional.of(event));
        when(repository.markFailedIfClaimed(
                        eq(id), eq(token), eq(OutboxStatus.FAILED), eq(now.plusMillis(2000)), eq("timeout"), eq(3)))
                .thenReturn(1);

        assertThat(service.markFailed(id, token, "timeout", 3)).isTrue();
    }

    @Test
    void exhaustedFailureTransitionsToTerminalDead() {
        OutboxEventJpaEntity event = event(2);
        UUID id = event.getId();
        UUID token = UUID.randomUUID();
        event.setStatus(OutboxStatus.PROCESSING);
        event.setClaimToken(token);
        event.setAttempts(2);
        when(repository.findById(id)).thenReturn(Optional.of(event));
        when(repository.markFailedIfClaimed(eq(id), eq(token), eq(OutboxStatus.DEAD), eq(null), eq("fatal"), eq(2)))
                .thenReturn(1);

        assertThat(service.markFailed(id, token, "fatal", 2)).isTrue();
    }

    @Test
    void staleClaimCannotBeMarkedFailed() {
        UUID id = UUID.randomUUID();
        UUID realToken = UUID.randomUUID();
        OutboxEventJpaEntity event = event(3);
        event.setStatus(OutboxStatus.PROCESSING);
        event.setClaimToken(realToken);
        when(repository.findById(id)).thenReturn(Optional.of(event));

        assertThat(service.markFailed(id, UUID.randomUUID(), "late failure", 3)).isFalse();
        verify(repository, never()).markFailedIfClaimed(any(), any(), any(), any(), any(), anyInt());
    }

    @Test
    void expiredLeaseIsRecoveredAndClearsFence() {
        OutboxEventJpaEntity event = event(3);
        event.setStatus(OutboxStatus.PROCESSING);
        event.setClaimToken(UUID.randomUUID());
        event.setLeaseUntil(now.minusSeconds(1));
        event.setAttempts(1);
        when(repository.findByStatusAndLeaseUntilBefore(OutboxStatus.PROCESSING, now))
                .thenReturn(List.of(event));

        assertThat(service.recoverAbandoned(Duration.ofMinutes(5))).isEqualTo(1);
        assertThat(event.getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(event.getClaimToken()).isNull();
        assertThat(event.getLeaseUntil()).isNull();
        assertThat(event.getNextAttemptAt()).isEqualTo(now);
        verify(repository).saveAll(List.of(event));
    }

    @Test
    void expiredLeaseAtMaxAttemptsBecomesDead() {
        OutboxEventJpaEntity event = event(2);
        event.setStatus(OutboxStatus.PROCESSING);
        event.setLeaseUntil(now.minusSeconds(1));
        event.setAttempts(2);
        when(repository.findByStatusAndLeaseUntilBefore(OutboxStatus.PROCESSING, now))
                .thenReturn(List.of(event));

        assertThat(service.recoverAbandoned(Duration.ofMinutes(5))).isEqualTo(1);
        assertThat(event.getStatus()).isEqualTo(OutboxStatus.DEAD);
        assertThat(event.getLastError()).contains("maximum retry attempts");
    }

    @Test
    void invalidLeaseRecoveryTimeoutDoesNotQueryOrRecover() {
        assertThat(service.recoverAbandoned(Duration.ZERO)).isZero();
        verify(repository, never()).findByStatusAndLeaseUntilBefore(any(), any());
    }

    private OutboxEventJpaEntity event(int maxAttempts) {
        return new OutboxEventJpaEntity(
                UUID.randomUUID(), "topic", "key", "Event", 1, "{}", now.minusSeconds(5), maxAttempts);
    }
}
