package com.tutornet.subscription.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.jackson.autoconfigure.JacksonAutoConfiguration;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(
        classes = JpaSubscriptionQuotaIT.PersistenceConfiguration.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE)
class JpaSubscriptionQuotaIT {
    private static final Instant AT = Instant.parse("2026-01-01T00:00:00Z");

    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:18-alpine");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private JpaSubscriptionStore store;

    @Autowired
    private JdbcTemplate jdbc;

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration(exclude = JacksonAutoConfiguration.class)
    @EntityScan(basePackageClasses = QuotaConsumptionJpaEntity.class)
    @EnableJpaRepositories(basePackageClasses = QuotaConsumptionRepository.class)
    @Import(JpaSubscriptionStore.class)
    static class PersistenceConfiguration {}

    @Test
    void cancelsAnUnseenRequestAndRejectsItsLateArrivalWithoutRefundingAnotherRequest() {
        UUID user = createAccount();
        UUID consumed = UUID.randomUUID();
        UUID cancelled = UUID.randomUUID();
        assertThat(store.consumeOnce(user, consumed, AT, null)).isTrue();

        assertThat(store.compensateOnce(user, cancelled, AT)).isTrue();
        assertThat(store.compensateOnce(user, cancelled, AT)).isTrue();
        assertThat(store.consumeOnce(user, cancelled, AT, null)).isFalse();
        assertThat(store.findByUserId(user).consumed()).isEqualTo(1);
    }

    @Test
    void replaysAnAcceptedRequestAndRefundsItExactlyOnce() {
        UUID user = createAccount();
        UUID request = UUID.randomUUID();

        assertThat(store.consumeOnce(user, request, AT, null)).isTrue();
        assertThat(store.consumeOnce(user, request, AT, null)).isTrue();
        assertThat(store.findByUserId(user).consumed()).isEqualTo(1);
        assertThat(store.compensateOnce(user, request, AT)).isTrue();
        assertThat(store.compensateOnce(user, request, AT)).isTrue();
        assertThat(store.consumeOnce(user, request, AT, null)).isFalse();
        assertThat(store.findByUserId(user).consumed()).isZero();
    }

    @Test
    void rejectsAnAcceptedRequestFromThePreviousQuotaEpochWithoutChangingItsAuditRow() {
        UUID user = createAccount();
        UUID request = UUID.randomUUID();
        UUID previousEpoch = store.findByUserId(user).quotaEpochId();
        assertThat(store.consumeOnce(user, request, AT, null)).isTrue();
        jdbc.update(
                "UPDATE subscription_accounts SET quota_epoch_id = ?, quota_consumed = 0 WHERE user_id = ?",
                UUID.randomUUID(),
                user);

        assertThat(store.consumeOnce(user, request, AT.plusSeconds(1), null)).isFalse();
        assertThat(store.findByUserId(user).consumed()).isZero();
        assertThat(jdbc.queryForObject("""
                SELECT quota_epoch_id FROM subscription_quota_consumptions
                WHERE request_id = ? AND consumed_at IS NOT NULL
                    AND compensated_at IS NULL AND cancelled_at IS NULL
                """, UUID.class, request)).isEqualTo(previousEpoch);
    }

    @Test
    void addsCancellationAfterOptionalMigrationsWithoutRewritingExistingConsumption() {
        var migrations = Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .schemas("quota_upgrade")
                .locations(
                        "classpath:db/migration/core",
                        "classpath:db/migration/optional/idempotency",
                        "classpath:db/migration/optional/outbox",
                        "classpath:db/migration/optional/inbox");
        migrations.target("300").load().migrate();
        UUID account = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO quota_upgrade.subscription_accounts
                    (id, user_id, plan, status, quota_limit, started_at, updated_at)
                VALUES (?, ?, 'FREE', 'ACTIVE', 3, current_timestamp, current_timestamp)
                """, account, UUID.randomUUID());
        UUID usage = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO quota_upgrade.subscription_quota_consumptions (id, subscription_id, request_id, consumed_at)
                VALUES (?, ?, ?, current_timestamp)
                """, usage, account, UUID.randomUUID());

        var upgrade = migrations.target("latest").load().migrate();

        assertThat(upgrade.migrationsExecuted).isEqualTo(1);
        assertThat(jdbc.queryForObject("""
                SELECT consumed_at IS NOT NULL AND cancelled_at IS NULL
                FROM quota_upgrade.subscription_quota_consumptions WHERE id = ?
                """, Boolean.class, usage)).isTrue();
    }

    private UUID createAccount() {
        UUID user = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO subscription_accounts
                    (id, user_id, quota_epoch_id, plan, status, quota_limit, started_at, updated_at)
                VALUES (?, ?, ?, 'FREE', 'ACTIVE', 3, current_timestamp, current_timestamp)
                """, UUID.randomUUID(), user, UUID.randomUUID());
        return user;
    }
}
