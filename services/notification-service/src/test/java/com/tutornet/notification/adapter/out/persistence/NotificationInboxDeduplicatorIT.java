package com.tutornet.notification.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tutornet.notification.application.port.out.NotificationEventDeduplicator;
import com.tutornet.notification.application.port.out.PushDeliveryClaim;
import com.tutornet.notification.application.port.out.PushDeliveryQueuePort;
import com.tutornet.notification.application.usecase.NotificationService;
import com.tutornet.notification.domain.IncomingEvent;
import com.tutornet.notification.platform.id.IdGenerator;
import com.tutornet.notification.platform.persistence.inbox.InboxEventRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.ObjectMapper;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = {"platform.messaging.inbox.enabled=true", "firebase.enabled=false"})
@Import(NotificationInboxDeduplicatorIT.PushQueueConfiguration.class)
class NotificationInboxDeduplicatorIT {

    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:18-alpine");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private NotificationEventDeduplicator deduplicator;

    @Autowired
    private InboxEventRepository repository;

    @Autowired
    private NotificationService notifications;

    @Autowired
    private PushDeliveryQueuePort pushQueue;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlatformTransactionManager transactions;

    @Test
    void executeOnce_actionFailureRollsBackClaimAndRedeliveryCommitsIt() {
        UUID eventId = UUID.randomUUID();
        String claimId = "notification-service:" + eventId;
        IllegalStateException failure = new IllegalStateException("Action failed");

        // Each delivery enters the inbox service's transaction independently.
        assertThatThrownBy(() -> deduplicator.executeOnce(eventId, () -> {
                    assertThat(repository.existsById(claimId)).isTrue();
                    throw failure;
                }))
                .isSameAs(failure);
        assertThat(repository.existsById(claimId)).isFalse();

        assertThat(deduplicator.executeOnce(eventId, () -> true)).isTrue();
        assertThat(repository.existsById(claimId)).isTrue();

        assertThat(deduplicator.executeOnce(eventId, () -> {
                    throw new AssertionError("Replay must not invoke the action");
                }))
                .isFalse();
    }

    @Test
    void notificationInboxAndPushJobAreCreatedOnceForDuplicateEvent() {
        UUID eventId = UUID.randomUUID();
        String inboxId = "notification-service:" + eventId;

        assertThat(notifications.receive(event(eventId))).isTrue();
        assertThat(notifications.receive(event(eventId))).isFalse();

        assertThat(jdbc.queryForObject("SELECT count(*) FROM platform_inbox_event WHERE id=?", Integer.class, inboxId))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM notifications WHERE source_event_id=?", Integer.class, eventId))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM notification_push_deliveries d JOIN notifications n"
                                + " ON n.id=d.notification_id WHERE n.source_event_id=?",
                        Integer.class,
                        eventId))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT to_regclass('public.notification_push_deliveries')", String.class))
                .isEqualTo("notification_push_deliveries");
    }

    @Test
    void concurrentClaimSkipsAJobLockedByAnotherTransaction() throws Exception {
        notifications.receive(event(UUID.randomUUID()));
        notifications.receive(event(UUID.randomUUID()));
        var executor = Executors.newSingleThreadExecutor();
        try {
            new TransactionTemplate(transactions).executeWithoutResult(status -> {
                UUID lockedId = jdbc.queryForObject("""
                        SELECT notification_id FROM notification_push_deliveries
                        WHERE status='PENDING' ORDER BY next_attempt_at, created_at, notification_id
                        LIMIT 1 FOR UPDATE
                        """, UUID.class);
                var claimFuture = executor.submit(() -> pushQueue.claimNext(Instant.now(), Duration.ofMinutes(5)));
                PushDeliveryClaim claim;
                try {
                    claim = claimFuture.get(10, TimeUnit.SECONDS).orElseThrow();
                } catch (Exception failure) {
                    throw new AssertionError("Concurrent queue claim failed", failure);
                }
                assertThat(claim.notificationId()).isNotEqualTo(lockedId);
            });
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void expiredClaimCanBeReclaimedAndOldTokenCannotCompleteIt() {
        notifications.receive(event(UUID.randomUUID()));
        Instant firstClaimAt = Instant.now().plusSeconds(1);
        PushDeliveryClaim expired =
                pushQueue.claimNext(firstClaimAt, Duration.ofSeconds(1)).orElseThrow();
        PushDeliveryClaim reclaimed = pushQueue
                .claimNext(firstClaimAt.plusSeconds(2), Duration.ofSeconds(5))
                .orElseThrow();

        assertThat(reclaimed.notificationId()).isEqualTo(expired.notificationId());
        assertThat(reclaimed.claimToken()).isNotEqualTo(expired.claimToken());
        assertThat(pushQueue.markAccepted(expired, firstClaimAt.plusSeconds(3))).isFalse();
        assertThat(pushQueue.markAccepted(reclaimed, firstClaimAt.plusSeconds(3)))
                .isTrue();
        assertThat(jdbc.queryForObject(
                        "SELECT status FROM notification_push_deliveries WHERE notification_id=?",
                        String.class,
                        reclaimed.notificationId()))
                .isEqualTo("ACCEPTED");
    }

    private static IncomingEvent event(UUID eventId) {
        return new IncomingEvent(
                eventId,
                "marketplace.offer.accepted",
                "marketplace-service",
                Map.of("tutorUserId", UUID.randomUUID().toString()));
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class PushQueueConfiguration {
        @Bean
        PushDeliveryQueuePort testPushDeliveryQueue(JdbcTemplate jdbc, ObjectMapper json, IdGenerator ids) {
            return new JdbcPushDeliveryQueue(jdbc, json, ids);
        }
    }
}
