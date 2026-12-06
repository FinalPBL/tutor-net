package com.tutornet.marketplace.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.tutornet.marketplace.application.port.out.ActiveSubjectGradeValidationPort;
import com.tutornet.marketplace.application.port.out.QuotaEntitlementPort;
import com.tutornet.marketplace.application.usecase.OpportunityService;
import com.tutornet.marketplace.domain.DomainException;
import com.tutornet.marketplace.domain.OpportunityDetails;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(
        properties = {
            "platform.security.mode=DENY_ALL",
            "platform.messaging.kafka.enabled=false",
            "platform.messaging.outbox.enabled=true",
            "platform.messaging.inbox.enabled=false"
        })
class JpaQuotaCompensationRecoveryRetryIT {
    private static final String RESOURCE_TYPE = "MARKETPLACE_REQUEST";
    private static final Instant START = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant FIRST_RECOVERY = START.plusSeconds(300);
    private static final Instant NEXT_RECOVERY = START.plusSeconds(600);

    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:18-alpine")
            .withDatabaseName("marketplace_test")
            .withUsername("marketplace_test")
            .withPassword("marketplace_test");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @MockitoBean
    private QuotaEntitlementPort quota;

    @MockitoBean
    private ActiveSubjectGradeValidationPort skill;

    @MockitoSpyBean
    private JpaQuotaCompensationRecovery recovery;

    @Autowired
    private QuotaCompensationRepository repository;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private OpportunityService opportunities;

    @Autowired
    private TransactionTemplate transaction;

    private final UUID userId = UUID.randomUUID();
    private final UUID requestId = UUID.randomUUID();
    private final UUID resourceId = UUID.randomUUID();
    private final ExecutorService executor = Executors.newFixedThreadPool(2);

    @AfterEach
    void shutDownWorkers() throws InterruptedException {
        executor.shutdownNow();
        assertThat(executor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    void retriesFailedCompensationWhenItsLeaseExpires() {
        UUID initialToken = prepareRemoteConsumption();
        when(quota.compensate(userId, requestId, RESOURCE_TYPE, resourceId))
                .thenThrow(new IllegalStateException("Subscription unavailable"))
                .thenReturn(true);

        recovery.recoverForUser(userId, FIRST_RECOVERY);

        var pending = intent();
        assertThat(pending.getStatus()).isEqualTo(QuotaCompensationJpaEntity.Status.PENDING);
        assertThat(pending.attemptToken()).isNotNull().isNotEqualTo(initialToken);

        recovery.recoverForUser(userId, NEXT_RECOVERY.minusSeconds(1));

        verify(quota).compensate(userId, requestId, RESOURCE_TYPE, resourceId);
        assertThat(intent().attemptToken()).isEqualTo(pending.attemptToken());
        assertThat(intent().getStatus()).isEqualTo(QuotaCompensationJpaEntity.Status.PENDING);

        recovery.recoverForUser(userId, NEXT_RECOVERY);

        verify(quota, times(2)).compensate(userId, requestId, RESOURCE_TYPE, resourceId);
        var completed = intent();
        assertThat(completed.attemptToken()).isNotNull().isNotEqualTo(pending.attemptToken());
        assertThat(completed.getStatus()).isEqualTo(QuotaCompensationJpaEntity.Status.COMPLETED);
    }

    @Test
    void completedCompensationStaysTerminalAcrossRepeatedRecovery() {
        prepareRemoteConsumption();
        when(quota.compensate(userId, requestId, RESOURCE_TYPE, resourceId)).thenReturn(true);

        recovery.recoverForUser(userId, FIRST_RECOVERY);
        UUID completedToken = intent().attemptToken();

        recovery.recoverForUser(userId, NEXT_RECOVERY);
        recovery.recoverForUser(userId, NEXT_RECOVERY.plusSeconds(300));

        verify(quota).compensate(userId, requestId, RESOURCE_TYPE, resourceId);
        var completed = intent();
        assertThat(completed.attemptToken()).isEqualTo(completedToken);
        assertThat(completed.getStatus()).isEqualTo(QuotaCompensationJpaEntity.Status.COMPLETED);
    }

    @Test
    void staleRemoteSuccessCannotCompleteTheNewRecoveryClaim() throws Exception {
        prepareRemoteConsumption();
        CountDownLatch staleEnteredRemote = new CountDownLatch(1);
        CountDownLatch releaseStale = new CountDownLatch(1);
        CountDownLatch currentEnteredRemote = new CountDownLatch(1);
        CountDownLatch releaseCurrent = new CountDownLatch(1);
        when(quota.compensate(userId, requestId, RESOURCE_TYPE, resourceId))
                .thenAnswer(call -> completeWhenReleased(staleEnteredRemote, releaseStale))
                .thenAnswer(call -> completeWhenReleased(currentEnteredRemote, releaseCurrent));

        Future<?> stale = executor.submit(() -> recovery.recoverForUser(userId, FIRST_RECOVERY));
        try {
            assertThat(staleEnteredRemote.await(10, TimeUnit.SECONDS)).isTrue();
            UUID staleToken = intent().attemptToken();
            Future<?> current = executor.submit(() -> recovery.recoverForUser(userId, NEXT_RECOVERY));
            assertThat(currentEnteredRemote.await(10, TimeUnit.SECONDS)).isTrue();
            UUID currentToken = intent().attemptToken();
            assertThat(currentToken).isNotNull().isNotEqualTo(staleToken);

            releaseStale.countDown();
            stale.get(10, TimeUnit.SECONDS);

            var pending = intent();
            assertThat(pending.attemptToken()).isEqualTo(currentToken);
            assertThat(pending.getStatus()).isEqualTo(QuotaCompensationJpaEntity.Status.PENDING);

            releaseCurrent.countDown();
            current.get(10, TimeUnit.SECONDS);

            var completed = intent();
            assertThat(completed.attemptToken()).isEqualTo(currentToken);
            assertThat(completed.getStatus()).isEqualTo(QuotaCompensationJpaEntity.Status.COMPLETED);
            verify(quota, times(2)).compensate(userId, requestId, RESOURCE_TYPE, resourceId);
        } finally {
            releaseStale.countDown();
            releaseCurrent.countDown();
        }
    }

    @Test
    void concurrentRecoveryCannotCompensateWhileTheCurrentClaimIsActive() throws Exception {
        prepareRemoteConsumption();
        CountDownLatch enteredRemote = new CountDownLatch(1);
        CountDownLatch releaseRemote = new CountDownLatch(1);
        when(quota.compensate(userId, requestId, RESOURCE_TYPE, resourceId))
                .thenAnswer(call -> completeWhenReleased(enteredRemote, releaseRemote))
                .thenReturn(true);

        Future<?> first = executor.submit(() -> recovery.recoverForUser(userId, FIRST_RECOVERY));
        try {
            assertThat(enteredRemote.await(10, TimeUnit.SECONDS)).isTrue();
            UUID activeToken = intent().attemptToken();
            Future<?> second = executor.submit(() -> recovery.recoverForUser(userId, FIRST_RECOVERY));
            second.get(10, TimeUnit.SECONDS);

            assertThat(intent().attemptToken()).isEqualTo(activeToken);
            assertThat(intent().getStatus()).isEqualTo(QuotaCompensationJpaEntity.Status.PENDING);

            releaseRemote.countDown();
            first.get(10, TimeUnit.SECONDS);

            verify(quota).compensate(userId, requestId, RESOURCE_TYPE, resourceId);
            verifyNoMoreInteractions(quota);
            assertThat(intent().getStatus()).isEqualTo(QuotaCompensationJpaEntity.Status.COMPLETED);
        } finally {
            releaseRemote.countDown();
        }
    }

    @Test
    void anotherResourceCannotReuseTheSubscriptionRequestKey() {
        UUID initialToken = prepareRemoteConsumption();

        assertThatThrownBy(() -> recovery.prepare(userId, requestId, RESOURCE_TYPE, UUID.randomUUID(), START))
                .isInstanceOf(DomainException.class)
                .hasMessage("Quota request is already recorded");
        assertThat(intent().attemptToken()).isEqualTo(initialToken);
        assertThat(repository.countByUserIdAndRequestId(userId, requestId)).isEqualTo(1);
    }

    @Test
    void recoversUnambiguousLegacyIntentWithoutARemoteMarker() {
        insertLegacyIntent(resourceId);
        when(quota.compensate(userId, requestId, RESOURCE_TYPE, resourceId)).thenReturn(true);

        recovery.recoverForUser(userId, FIRST_RECOVERY);

        assertThat(intent().attemptToken()).isNotNull();
        assertThat(intent().getStatus()).isEqualTo(QuotaCompensationJpaEntity.Status.COMPLETED);
    }

    @Test
    void leavesAmbiguousLegacyIntentsPending() {
        insertLegacyIntent(resourceId);
        insertLegacyIntent(UUID.randomUUID());

        recovery.recoverForUser(userId, FIRST_RECOVERY);

        assertThat(intent().attemptToken()).isNull();
        assertThat(intent().getStatus()).isEqualTo(QuotaCompensationJpaEntity.Status.PENDING);
        verifyNoMoreInteractions(quota);
    }

    @Test
    void boundsRecoveryAndReachesLaterEligibleIntentsPastLegacyDuplicates() {
        for (int i = 0; i < 6; i++) {
            insertLegacyIntent(UUID.randomUUID());
        }
        UUID lastRequest = UUID.randomUUID();
        UUID lastResource = UUID.randomUUID();
        for (int i = 0; i < 5; i++) {
            recovery.prepare(userId, UUID.randomUUID(), RESOURCE_TYPE, UUID.randomUUID(), START.plusSeconds(i + 1));
        }
        recovery.prepare(userId, lastRequest, RESOURCE_TYPE, lastResource, START.plusSeconds(6));
        when(quota.compensate(eq(userId), any(), eq(RESOURCE_TYPE), any())).thenReturn(true);

        recovery.recoverForUser(userId, NEXT_RECOVERY);

        verify(quota, times(5)).compensate(eq(userId), any(), eq(RESOURCE_TYPE), any());
        assertThat(repository.findByUserIdAndStatus(userId, QuotaCompensationJpaEntity.Status.PENDING))
                .hasSize(7);

        recovery.recoverForUser(userId, NEXT_RECOVERY);

        verify(quota).compensate(userId, lastRequest, RESOURCE_TYPE, lastResource);
        assertThat(repository.findByUserIdAndStatus(userId, QuotaCompensationJpaEntity.Status.PENDING))
                .hasSize(6)
                .allSatisfy(row -> {
                    assertThat(row.getRequestId()).isEqualTo(requestId);
                    assertThat(row.attemptToken()).isNull();
                });
    }

    @Test
    void failedRefundsDoNotStarveNewerEligibleIntentWhenLeasesExpire() {
        var olderRequests = new ArrayList<UUID>();
        for (int i = 0; i < 5; i++) {
            UUID olderRequest = UUID.randomUUID();
            UUID olderResource = UUID.randomUUID();
            olderRequests.add(olderRequest);
            UUID token = recovery.prepare(userId, olderRequest, RESOURCE_TYPE, olderResource, START.plusSeconds(i));
            recovery.markRemoteConsumed(
                    userId, olderRequest, RESOURCE_TYPE, olderResource, token, START.plusSeconds(i));
            var refund = when(quota.compensate(userId, olderRequest, RESOURCE_TYPE, olderResource));
            if (i % 2 == 0) {
                refund.thenReturn(false);
            } else {
                refund.thenThrow(new IllegalStateException("Quota consumption belongs to a different quota epoch"));
            }
        }
        Instant newerAt = START.plusSeconds(5);
        UUID newerToken = recovery.prepare(userId, requestId, RESOURCE_TYPE, resourceId, newerAt);
        recovery.markRemoteConsumed(userId, requestId, RESOURCE_TYPE, resourceId, newerToken, newerAt);
        when(quota.compensate(userId, requestId, RESOURCE_TYPE, resourceId)).thenReturn(true);

        recovery.recoverForUser(userId, NEXT_RECOVERY);

        verify(quota, times(5)).compensate(eq(userId), any(), eq(RESOURCE_TYPE), any());
        assertThat(intent().getStatus()).isEqualTo(QuotaCompensationJpaEntity.Status.PENDING);

        recovery.recoverForUser(userId, NEXT_RECOVERY.plusSeconds(301));

        verify(quota, times(10)).compensate(eq(userId), any(), eq(RESOURCE_TYPE), any());
        verify(quota).compensate(userId, requestId, RESOURCE_TYPE, resourceId);
        assertThat(intent().getStatus()).isEqualTo(QuotaCompensationJpaEntity.Status.COMPLETED);
        assertThat(repository.findByUserIdAndStatus(userId, QuotaCompensationJpaEntity.Status.PENDING))
                .extracting(QuotaCompensationJpaEntity::getRequestId)
                .containsExactlyInAnyOrderElementsOf(olderRequests);
    }

    @Test
    void explicitRequestKeyKeepsRemoteCallsOutsideTheTransactionAndCommitsLocally() {
        UUID pendingRequest = UUID.randomUUID();
        recovery.prepare(userId, pendingRequest, RESOURCE_TYPE, resourceId, Instant.EPOCH);
        when(quota.compensate(userId, pendingRequest, RESOURCE_TYPE, resourceId))
                .thenAnswer(call -> {
                    assertThat(TransactionSynchronizationManager.isActualTransactionActive())
                            .isFalse();
                    return true;
                });
        doAnswer(call -> {
                    assertThat(TransactionSynchronizationManager.isActualTransactionActive())
                            .isFalse();
                    return null;
                })
                .when(skill)
                .validate(any(), any());
        when(quota.consume(eq(userId), eq(requestId), eq(RESOURCE_TYPE), any())).thenAnswer(call -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive())
                    .isFalse();
            return true;
        });

        var created = transaction.execute(status -> {
            var saved = opportunities.create(userId, opportunityDetails(), requestId);
            assertThat(TransactionSynchronizationManager.isActualTransactionActive())
                    .isTrue();
            return saved;
        });

        verify(quota).compensate(userId, pendingRequest, RESOURCE_TYPE, resourceId);
        assertThat(opportunities.get(created.id()).id()).isEqualTo(created.id());
        assertThat(repository
                        .findByUserIdAndRequestIdAndResourceTypeAndResourceId(
                                userId, requestId, RESOURCE_TYPE, created.id())
                        .orElseThrow()
                        .committed())
                .isTrue();
    }

    @Test
    void rollsBackOpportunityAndCommitMarkerTogetherWhenLocalCommitFails() {
        when(quota.consume(eq(userId), any(), eq(RESOURCE_TYPE), any())).thenAnswer(call -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive())
                    .isFalse();
            return true;
        });
        var failure = new IllegalStateException("local commit failed");
        doAnswer(call -> {
                    assertThat(TransactionSynchronizationManager.isActualTransactionActive())
                            .isTrue();
                    call.callRealMethod();
                    throw failure;
                })
                .when(recovery)
                .markCommitted(eq(userId), any(), eq(RESOURCE_TYPE), any(), any(), any());

        assertThatThrownBy(() -> opportunities.create(userId, opportunityDetails()))
                .isSameAs(failure);

        assertThat(opportunities.listMine(userId)).isEmpty();
        assertThat(repository.findByUserIdAndStatus(userId, QuotaCompensationJpaEntity.Status.PENDING))
                .singleElement()
                .satisfies(row -> assertThat(row.committed()).isFalse());
        assertThat(jdbc.queryForObject("""
                SELECT remote_consumed_at IS NOT NULL
                FROM marketplace_quota_compensations WHERE user_id = ?
                """, Boolean.class, userId)).isTrue();
    }

    private static OpportunityDetails opportunityDetails() {
        return new OpportunityDetails(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "Math",
                "Algebra",
                OpportunityDetails.TeachingMode.ONLINE,
                null,
                null,
                "Meet",
                1,
                null,
                null,
                null,
                false,
                null,
                Set.of());
    }

    @Test
    void upgradesExistingJournalRowsWithDuplicateRequestKeys() {
        var migrations = Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .schemas("quota_upgrade")
                .locations("classpath:db/migration/core", "classpath:db/migration/optional/outbox");
        migrations.target("403").load().migrate();
        for (UUID legacyResource : Set.of(resourceId, UUID.randomUUID())) {
            jdbc.update("""
                    INSERT INTO quota_upgrade.marketplace_quota_compensations
                        (id, user_id, request_id, resource_type, resource_id, status, next_attempt_at, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, 'PENDING', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                    """, UUID.randomUUID(), userId, requestId, RESOURCE_TYPE, legacyResource);
        }

        var upgrade = migrations.target("latest").load().migrate();

        assertThat(upgrade.migrationsExecuted).isEqualTo(2);
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM quota_upgrade.marketplace_quota_compensations
                WHERE attempt_token IS NULL AND lease_until IS NULL AND status = 'PENDING'
                """, Long.class)).isEqualTo(2L);
    }

    private void insertLegacyIntent(UUID legacyResourceId) {
        jdbc.update(
                """
                INSERT INTO marketplace_quota_compensations
                    (id, user_id, request_id, resource_type, resource_id, status, next_attempt_at, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, 'PENDING', ?, ?, ?)
                """,
                UUID.randomUUID(),
                userId,
                requestId,
                RESOURCE_TYPE,
                legacyResourceId,
                Timestamp.from(START),
                Timestamp.from(START),
                Timestamp.from(START));
    }

    private UUID prepareRemoteConsumption() {
        UUID initialToken = recovery.prepare(userId, requestId, RESOURCE_TYPE, resourceId, START);
        recovery.markRemoteConsumed(userId, requestId, RESOURCE_TYPE, resourceId, initialToken, START.plusSeconds(1));
        return initialToken;
    }

    private QuotaCompensationJpaEntity intent() {
        return repository
                .findByUserIdAndRequestIdAndResourceTypeAndResourceId(userId, requestId, RESOURCE_TYPE, resourceId)
                .orElseThrow();
    }

    private static boolean completeWhenReleased(CountDownLatch entered, CountDownLatch release)
            throws InterruptedException {
        entered.countDown();
        assertThat(release.await(20, TimeUnit.SECONDS)).isTrue();
        return true;
    }
}
