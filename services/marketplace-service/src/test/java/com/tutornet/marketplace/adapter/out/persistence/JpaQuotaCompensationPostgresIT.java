package com.tutornet.marketplace.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.tutornet.marketplace.application.port.out.QuotaEntitlementPort;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Real PostgreSQL proof for lease fencing, recovery, and local transaction ordering. */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = {
    // This IT proves repository/recovery transaction behavior, not HTTP authorization.
    // Keep production security fail-closed; PERMIT_ALL is reserved for explicit local/test profiles.
    "platform.security.mode=DENY_ALL",
    "platform.messaging.kafka.enabled=false",
    // MarketplaceEventJournal is a required collaborator for these persistence scenarios.
    "platform.messaging.outbox.enabled=true",
    "platform.messaging.inbox.enabled=false"
})
class JpaQuotaCompensationPostgresIT {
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

    @Autowired
    private QuotaCompensationRepository repository;

    @Autowired
    private JpaQuotaCompensationRecovery recovery;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private final ExecutorService executor = Executors.newFixedThreadPool(2);
    private final UUID userId = UUID.randomUUID();
    private final UUID requestId = UUID.randomUUID();
    private final UUID resourceId = UUID.randomUUID();
    private final Instant start = Instant.parse("2026-01-01T00:00:00Z");

    @BeforeEach
    void setUp() {
        repository.deleteAll();
        when(quota.compensate(userId, requestId, "MARKETPLACE_REQUEST", resourceId)).thenReturn(true);
    }

    @AfterEach
    void tearDown() throws Exception {
        executor.shutdownNow();
        assertThat(executor.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    void staleLeaseCannotMarkAfterRecoveryReclaimsTheIntent() {
        UUID staleToken = recovery.prepare(userId, requestId, "MARKETPLACE_REQUEST", resourceId, start);
        UUID recoveryToken = recovery.claimForRecovery(
                userId, requestId, "MARKETPLACE_REQUEST", resourceId, start.plusSeconds(301));

        assertThat(recoveryToken).isNotEqualTo(staleToken);
        assertThatThrownBy(() -> recovery.markRemoteConsumed(
                        userId, requestId, "MARKETPLACE_REQUEST", resourceId, staleToken, start.plusSeconds(302)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Quota compensation attempt is no longer current");
    }

    @Test
    void remoteSuccessMarkerSurvivesLostResponseAndRecoveryCompensatesOnce() {
        UUID token = recovery.prepare(userId, requestId, "MARKETPLACE_REQUEST", resourceId, start);
        recovery.markRemoteConsumed(userId, requestId, "MARKETPLACE_REQUEST", resourceId, token, start.plusSeconds(1));

        recovery.recoverForUser(userId, start.plusSeconds(301));
        recovery.recoverForUser(userId, start.plusSeconds(602));

        verify(quota).compensate(userId, requestId, "MARKETPLACE_REQUEST", resourceId);
        assertThat(repository.findByUserIdAndRequestIdAndResourceTypeAndResourceId(
                        userId, requestId, "MARKETPLACE_REQUEST", resourceId).orElseThrow().getStatus())
                .isEqualTo(QuotaCompensationJpaEntity.Status.COMPLETED);
    }

    @Test
    void localCommitFailureLeavesRemoteSuccessRecoverable() {
        UUID token = recovery.prepare(userId, requestId, "MARKETPLACE_REQUEST", resourceId, start);
        recovery.markRemoteConsumed(userId, requestId, "MARKETPLACE_REQUEST", resourceId, token, start.plusSeconds(1));

        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        transaction.executeWithoutResult(status -> {
            recovery.markCommitted(userId, requestId, "MARKETPLACE_REQUEST", resourceId, token, start.plusSeconds(2));
            status.setRollbackOnly();
        });

        recovery.recoverForUser(userId, start.plusSeconds(301));
        verify(quota).compensate(userId, requestId, "MARKETPLACE_REQUEST", resourceId);
    }

    @Test
    void recoveryCannotRefundWhileLocalCommitHoldsTheIntentLock() throws Exception {
        UUID token = recovery.prepare(userId, requestId, "MARKETPLACE_REQUEST", resourceId, start);
        recovery.markRemoteConsumed(userId, requestId, "MARKETPLACE_REQUEST", resourceId, token, start.plusSeconds(1));
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);

        Future<?> localCommit = executor.submit(() -> {
            TransactionTemplate transaction = new TransactionTemplate(transactionManager);
            transaction.executeWithoutResult(status -> {
                recovery.markCommitted(userId, requestId, "MARKETPLACE_REQUEST", resourceId, token, start.plusSeconds(2));
                locked.countDown();
                await(release);
            });
        });
        assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();

        Future<?> recoveryRun = executor.submit(() -> recovery.recoverForUser(userId, start.plusSeconds(301)));
        Thread.sleep(250);
        release.countDown();
        localCommit.get(10, TimeUnit.SECONDS);
        recoveryRun.get(10, TimeUnit.SECONDS);

        verify(quota, never()).compensate(userId, requestId, "MARKETPLACE_REQUEST", resourceId);
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(10, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while holding PostgreSQL transaction", interrupted);
        }
    }
}
