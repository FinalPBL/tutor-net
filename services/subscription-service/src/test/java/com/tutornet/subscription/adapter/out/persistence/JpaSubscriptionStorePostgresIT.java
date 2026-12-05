package com.tutornet.subscription.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutornet.subscription.domain.QuotaPolicy;
import java.sql.Types;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.SqlParameterValue;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Real PostgreSQL proof for the cancellation fence; Docker-gated and never a fake repository test. */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(
        properties = {
            // This test exercises persistence only; keep production authorization fail-closed.
            "platform.security.mode=DENY_ALL",
            "platform.messaging.kafka.enabled=false",
            "platform.messaging.outbox.enabled=false",
            "platform.messaging.inbox.enabled=false"
        })
class JpaSubscriptionStorePostgresIT {
    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:18-alpine")
            .withDatabaseName("subscription_test")
            .withUsername("subscription_test")
            .withPassword("subscription_test");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private JpaSubscriptionStore store;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private UUID subscriptionId;
    private UUID userId;
    private UUID originalEpoch;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        subscriptionId = UUID.randomUUID();
        originalEpoch = UUID.randomUUID();
        jdbc.update("DELETE FROM subscription_quota_consumptions");
        jdbc.update("DELETE FROM subscription_accounts");
        jdbc.update(
                "INSERT INTO subscription_accounts "
                        + "(id, user_id, plan, status, quota_limit, quota_consumed, started_at, quota_epoch_id, updated_at) "
                        + "VALUES (?, ?, 'FREE', 'ACTIVE', 2, 0, ?, ?, ?)",
                subscriptionId,
                userId,
                timestamp(Instant.EPOCH),
                originalEpoch,
                timestamp(Instant.EPOCH));
    }

    @AfterEach
    void tearDown() throws Exception {
        executor.shutdownNow();
        assertThat(executor.awaitTermination(5, TimeUnit.SECONDS)).isTrue();
    }

    @Test
    void lateConsumeAfterRecoveryCannotReopenRequestAfterEpochReset() throws Exception {
        UUID requestId = UUID.randomUUID();
        Instant recoveredAt = Instant.parse("2026-01-01T00:00:00Z");

        assertThat(store.compensateOnce(userId, requestId, recoveredAt)).isTrue();
        UUID nextEpoch = UUID.randomUUID();
        jdbc.update(
                "UPDATE subscription_accounts SET quota_epoch_id = ?, quota_consumed = 0, updated_at = ? WHERE id = ?",
                nextEpoch,
                timestamp(recoveredAt.plusSeconds(1)),
                subscriptionId);

        Future<Boolean> delayedConsume = executor.submit(
                () -> store.consumeOnce(userId, requestId, recoveredAt.plusSeconds(2), new QuotaPolicy(Map.of())));

        assertThat(delayedConsume.get(10, TimeUnit.SECONDS)).isFalse();
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM subscription_quota_consumptions "
                                + "WHERE subscription_id = ? AND request_id = ? AND cancelled_at IS NOT NULL",
                        Integer.class,
                        subscriptionId,
                        requestId))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "SELECT quota_consumed FROM subscription_accounts WHERE id = ?", Integer.class, subscriptionId))
                .isZero();
        assertThat(jdbc.queryForObject(
                        "SELECT quota_epoch_id FROM subscription_quota_consumptions "
                                + "WHERE subscription_id = ? AND request_id = ?",
                        UUID.class,
                        subscriptionId,
                        requestId))
                .isEqualTo(originalEpoch);
    }

    private static SqlParameterValue timestamp(Instant value) {
        return new SqlParameterValue(Types.TIMESTAMP_WITH_TIMEZONE, value.atOffset(ZoneOffset.UTC));
    }
}
