package com.tutornet.identity.platform.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tutornet.identity.platform.persistence.inbox.*;
import com.tutornet.identity.platform.persistence.outbox.*;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@org.springframework.test.context.ActiveProfiles("platform-persistence-test")
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(
        classes = PlatformPersistenceIT.Config.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {
            "platform.messaging.inbox.enabled=true",
            "platform.messaging.outbox.enabled=true",
            "platform.scheduling.enabled=false",
            "spring.jpa.hibernate.ddl-auto=validate",
            "spring.flyway.locations=classpath:db/migration/optional/inbox,classpath:db/migration/optional/outbox"
        })
class PlatformPersistenceIT {
    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:18-alpine");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", postgres::getJdbcUrl);
        properties.add("spring.datasource.username", postgres::getUsername);
        properties.add("spring.datasource.password", postgres::getPassword);
    }

    @Configuration(proxyBeanMethods = false)
    @org.springframework.context.annotation.Profile("platform-persistence-test")
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = {InboxEventJpaEntity.class, OutboxEventJpaEntity.class})
    @EnableJpaRepositories(basePackageClasses = {InboxEventRepository.class, OutboxEventRepository.class})
    @Import({InboxService.class, OutboxPersistenceService.class})
    static class Config {
        @Bean
        Clock clock() {
            return Clock.systemUTC();
        }
    }

    @Autowired
    InboxService inbox;

    @Autowired
    OutboxPersistenceService outbox;

    @Autowired
    OutboxEventRepository events;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void simultaneousDeliveriesExecuteActionOnlyOnce() throws Exception {
        UUID event = UUID.randomUUID();
        AtomicInteger executions = new AtomicInteger();
        CountDownLatch firstClaimed = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);
        CountDownLatch secondStarted = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> inbox.executeOnce("test", event, () -> {
                executions.incrementAndGet();
                firstClaimed.countDown();
                await(releaseFirst);
            }));
            try {
                assertThat(firstClaimed.await(10, TimeUnit.SECONDS)).isTrue();
                var second = executor.submit(() -> {
                    secondStarted.countDown();
                    return inbox.executeOnce("test", event, executions::incrementAndGet);
                });
                assertThat(secondStarted.await(10, TimeUnit.SECONDS)).isTrue();
                awaitBlockedInboxInsert();
                releaseFirst.countDown();
                assertThat(first.get(10, TimeUnit.SECONDS)).isTrue();
                assertThat(second.get(10, TimeUnit.SECONDS)).isFalse();
                assertThat(executions.get()).isEqualTo(1);
            } finally {
                releaseFirst.countDown();
            }
        }
    }

    @Test
    void failedActionRollsBackClaimAndAllowsRetry() {
        UUID event = UUID.randomUUID();
        assertThatThrownBy(() -> inbox.executeOnce("test", event, () -> {
                    throw new IllegalStateException("rollback");
                }))
                .isInstanceOf(IllegalStateException.class);
        assertThat(inbox.executeOnce("test", event, () -> {})).isTrue();
        assertThat(inbox.executeOnce("test", event, () -> {})).isFalse();
    }

    @Test
    void recoverySkipsPublisherLockAndDoesNotOverwritePublishedState() throws Exception {
        UUID id = expiredEvent();
        try (var connection = java.sql.DriverManager.getConnection(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())) {
            connection.setAutoCommit(false);
            try (var lock =
                    connection.prepareStatement("SELECT id FROM platform_outbox_event WHERE id = ? FOR UPDATE")) {
                lock.setObject(1, id);
                lock.executeQuery().close();
            }
            try (var executor = Executors.newSingleThreadExecutor()) {
                var recovered = executor.submit(() -> outbox.recoverAbandoned(Duration.ofMinutes(5)));
                try {
                    assertThat(recovered.get(5, TimeUnit.SECONDS)).isZero();
                } finally {
                    try (var update = connection.prepareStatement(
                            "UPDATE platform_outbox_event SET status = 'PUBLISHED', claim_token = NULL, lease_until = NULL WHERE id = ?")) {
                        update.setObject(1, id);
                        update.executeUpdate();
                    }
                    connection.commit();
                }
            }
        }
        assertThat(outbox.recoverAbandoned(Duration.ofMinutes(5))).isZero();
        assertThat(events.findById(id).orElseThrow().getStatus()).isEqualTo(OutboxStatus.PUBLISHED);
    }

    @Test
    void recoveredClaimRejectsStaleWorkerAndCanBeReclaimed() {
        UUID id = expiredEvent();
        UUID oldToken = events.findById(id).orElseThrow().getClaimToken();
        assertThat(outbox.recoverAbandoned(Duration.ofMinutes(5))).isEqualTo(1);
        assertThat(outbox.markPublished(id, oldToken)).isFalse();
        var claimed = outbox.claimBatch(1, Duration.ofMinutes(5));
        assertThat(claimed).hasSize(1);
        assertThat(claimed.getFirst().getClaimToken()).isNotEqualTo(oldToken);
        assertThat(outbox.markPublished(id, claimed.getFirst().getClaimToken())).isTrue();
    }

    private void awaitBlockedInboxInsert() throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            Integer waiting = jdbc.queryForObject("""
                    SELECT count(*) FROM pg_stat_activity
                    WHERE datname = current_database() AND wait_event_type = 'Lock'
                      AND query LIKE '%platform_inbox_event%'
                    """, Integer.class);
            if (waiting != null && waiting > 0) return;
            Thread.sleep(20);
        }
        throw new AssertionError("Second delivery never waited for the first inbox transaction");
    }

    private UUID expiredEvent() {
        UUID id = UUID.randomUUID();
        var event = new OutboxEventJpaEntity(id, "topic", "key", "Event", 1, "{}", Instant.now());
        event.setStatus(OutboxStatus.PROCESSING);
        event.setClaimToken(UUID.randomUUID());
        event.setLeaseUntil(Instant.now().minusSeconds(30));
        event.setAttempts(1);
        events.saveAndFlush(event);
        return id;
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS))
                throw new IllegalStateException("Timed out waiting for test transaction");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(ex);
        }
    }
}
