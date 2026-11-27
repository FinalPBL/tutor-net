package com.tutornet.socialcontent.platform.idempotency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class IdempotencyStoreTest {
    @Mock
    private IdempotencyRecordRepository repository;

    private final Instant now = Instant.parse("2026-09-10T12:00:00Z");
    private IdempotencyStore store;

    @BeforeEach
    void setUp() {
        store = new IdempotencyStore(repository, Clock.fixed(now, ZoneId.of("UTC")));
    }

    @Test
    void claimsNewScopedKey() {
        IdempotencyScope scope = scope("actor:one");
        when(repository.findByOperationScopeAndCallerScopeAndKey("create", "actor:one", "key-1"))
                .thenReturn(Optional.empty());
        when(repository.insertIfNotExists(
                        any(UUID.class),
                        eq("create"),
                        eq("actor:one"),
                        eq("key-1"),
                        eq("fp-1"),
                        eq(now),
                        eq(now.plus(Duration.ofMinutes(10)))))
                .thenReturn(1);

        IdempotencyStore.Claim claim = store.claim(scope, "fp-1", Duration.ofMinutes(10));

        assertThat(claim.status()).isEqualTo(IdempotencyStore.Status.ACQUIRED);
        verify(repository)
                .insertIfNotExists(
                        any(UUID.class),
                        eq("create"),
                        eq("actor:one"),
                        eq("key-1"),
                        eq("fp-1"),
                        eq(now),
                        eq(now.plus(Duration.ofMinutes(10))));
    }

    @Test
    void differentCallersDoNotCollide() {
        IdempotencyScope first = scope("actor:one");
        IdempotencyScope second = scope("actor:two");
        when(repository.findByOperationScopeAndCallerScopeAndKey("create", "actor:one", "key-1"))
                .thenReturn(Optional.empty());
        when(repository.findByOperationScopeAndCallerScopeAndKey("create", "actor:two", "key-1"))
                .thenReturn(Optional.empty());
        when(repository.insertIfNotExists(any(), eq("create"), eq("actor:one"), eq("key-1"), eq("fp"), eq(now), any()))
                .thenReturn(1);
        when(repository.insertIfNotExists(any(), eq("create"), eq("actor:two"), eq("key-1"), eq("fp"), eq(now), any()))
                .thenReturn(1);

        assertThat(store.claim(first, "fp", Duration.ofMinutes(10)).status())
                .isEqualTo(IdempotencyStore.Status.ACQUIRED);
        assertThat(store.claim(second, "fp", Duration.ofMinutes(10)).status())
                .isEqualTo(IdempotencyStore.Status.ACQUIRED);
    }

    @Test
    void sameCallerAndKeyCanBeUsedForDifferentOperations() {
        IdempotencyScope create = scope("actor:one");
        IdempotencyScope update = new IdempotencyScope("update", "actor:one", new IdempotencyKey("key-1"));
        when(repository.findByOperationScopeAndCallerScopeAndKey("create", "actor:one", "key-1"))
                .thenReturn(Optional.empty());
        when(repository.findByOperationScopeAndCallerScopeAndKey("update", "actor:one", "key-1"))
                .thenReturn(Optional.empty());
        when(repository.insertIfNotExists(any(), eq("create"), eq("actor:one"), eq("key-1"), eq("fp"), eq(now), any()))
                .thenReturn(1);
        when(repository.insertIfNotExists(any(), eq("update"), eq("actor:one"), eq("key-1"), eq("fp"), eq(now), any()))
                .thenReturn(1);

        assertThat(store.claim(create, "fp", Duration.ofMinutes(10)).status())
                .isEqualTo(IdempotencyStore.Status.ACQUIRED);
        assertThat(store.claim(update, "fp", Duration.ofMinutes(10)).status())
                .isEqualTo(IdempotencyStore.Status.ACQUIRED);
    }

    @Test
    void replaysSameScopeCallerKeyAndFingerprint() {
        IdempotencyRecordJpaEntity row = row("actor:one", "fp", now.plus(Duration.ofMinutes(10)));
        row.setState("COMPLETED");
        row.setResponseStatus(201);
        row.setResponseContentType("text/plain");
        row.setResponseBody("created");
        when(repository.findByOperationScopeAndCallerScopeAndKey("create", "actor:one", "key-1"))
                .thenReturn(Optional.of(row));

        IdempotencyStore.Claim claim = store.claim(scope("actor:one"), "fp", Duration.ofMinutes(10));

        assertThat(claim.status()).isEqualTo(IdempotencyStore.Status.REPLAY);
        assertThat(claim.responseContentType()).isEqualTo("text/plain");
        assertThat(claim.responseBody()).isEqualTo("created");
    }

    @Test
    void rejectsDifferentFingerprintWithinSameScope() {
        when(repository.findByOperationScopeAndCallerScopeAndKey("create", "actor:one", "key-1"))
                .thenReturn(Optional.of(row("actor:one", "old", now.plus(Duration.ofMinutes(10)))));

        assertThat(store.claim(scope("actor:one"), "new", Duration.ofMinutes(10))
                        .status())
                .isEqualTo(IdempotencyStore.Status.CONFLICT);
    }

    @Test
    void expiredScopeIsReclaimed() {
        IdempotencyRecordJpaEntity row = row("actor:one", "old", now);
        when(repository.findByOperationScopeAndCallerScopeAndKey("create", "actor:one", "key-1"))
                .thenReturn(Optional.of(row));

        assertThat(store.claim(scope("actor:one"), "new", Duration.ofMinutes(10))
                        .status())
                .isEqualTo(IdempotencyStore.Status.ACQUIRED);
        assertThat(row.getRequestFingerprint()).isEqualTo("new");
        verify(repository).saveAndFlush(row);
    }

    @Test
    void evaluatesConcurrentInsertFailureReturnsReplayIfFound() {
        IdempotencyRecordJpaEntity row = row("actor:one", "fp", now.plus(Duration.ofMinutes(10)));
        row.setState("COMPLETED");
        when(repository.findByOperationScopeAndCallerScopeAndKey("create", "actor:one", "key-1"))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.of(row));
        when(repository.insertIfNotExists(any(), eq("create"), eq("actor:one"), eq("key-1"), eq("fp"), eq(now), any()))
                .thenReturn(0);

        assertThat(store.claim(scope("actor:one"), "fp", Duration.ofMinutes(10)).status())
                .isEqualTo(IdempotencyStore.Status.REPLAY);
    }

    @Test
    void evaluatesConcurrentInsertFailureReturnsInProgressIfNotFound() {
        when(repository.findByOperationScopeAndCallerScopeAndKey("create", "actor:one", "key-1"))
                .thenReturn(Optional.empty())
                .thenReturn(Optional.empty());
        when(repository.insertIfNotExists(any(), eq("create"), eq("actor:one"), eq("key-1"), eq("fp"), eq(now), any()))
                .thenReturn(0);

        assertThat(store.claim(scope("actor:one"), "fp", Duration.ofMinutes(10)).status())
                .isEqualTo(IdempotencyStore.Status.IN_PROGRESS);
    }

    @Test
    void completesWithResponseMediaType() {
        when(repository.completeIfInProgress("create", "actor:one", "key-1", "fp", 202, "text/plain", "accepted"))
                .thenReturn(1);

        assertThat(store.complete(scope("actor:one"), "fp", 202, "text/plain", "accepted"))
                .isTrue();

        verify(repository).completeIfInProgress("create", "actor:one", "key-1", "fp", 202, "text/plain", "accepted");
    }

    @Test
    void purgesExpired() {
        when(repository.deleteExpiredBatch(eq(now), eq(50))).thenReturn(2);
        assertThat(store.purgeExpired(50)).isEqualTo(2);
    }

    private IdempotencyScope scope(String caller) {
        return new IdempotencyScope("create", caller, new IdempotencyKey("key-1"));
    }

    private IdempotencyRecordJpaEntity row(String caller, String fingerprint, Instant expiry) {
        return new IdempotencyRecordJpaEntity(
                java.util.UUID.randomUUID(), "create", caller, "key-1", fingerprint, now.minusSeconds(5), expiry);
    }
}
