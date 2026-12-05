package com.tutornet.notification.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.tutornet.notification.application.port.out.NotificationEventDeduplicator;
import com.tutornet.notification.platform.persistence.inbox.InboxEventRepository;
import com.tutornet.notification.platform.persistence.inbox.InboxService;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

@ExtendWith(MockitoExtension.class)
class NotificationInboxDeduplicatorTest {

    private static final String CONSUMER = "notification-service";
    private static final Instant NOW = Instant.parse("2026-12-04T00:00:00Z");

    @Mock
    private InboxEventRepository repository;

    private NotificationInboxDeduplicator deduplicator;

    @BeforeEach
    void setUp() {
        InboxService inboxService = new InboxService(repository, Clock.fixed(NOW, ZoneOffset.UTC));
        deduplicator = new NotificationInboxDeduplicator(inboxService);
    }

    @Test
    void executeOnce_firstDeliveryAndActionSucceeds_claimsInboxAndReturnsTrue() {
        UUID eventId = UUID.randomUUID();
        String expectedId = CONSUMER + ":" + eventId;
        AtomicInteger executions = new AtomicInteger();
        when(repository.insertIfAbsent(expectedId, CONSUMER, eventId.toString(), NOW))
                .thenReturn(1);

        boolean result = deduplicator.executeOnce(eventId, () -> {
            executions.incrementAndGet();
            return true;
        });

        assertThat(result).isTrue();
        assertThat(executions.get()).isEqualTo(1);
        verify(repository).insertIfAbsent(expectedId, CONSUMER, eventId.toString(), NOW);
    }

    @Test
    void executeOnce_duplicateDelivery_skipsActionAndReturnsFalse() {
        UUID eventId = UUID.randomUUID();
        AtomicInteger executions = new AtomicInteger();
        stubInsertIfAbsentOncePerKey();

        boolean first = deduplicator.executeOnce(eventId, () -> {
            executions.incrementAndGet();
            return true;
        });
        boolean duplicate = deduplicator.executeOnce(eventId, () -> {
            executions.incrementAndGet();
            return true;
        });

        assertThat(first).isTrue();
        assertThat(duplicate).isFalse();
        assertThat(executions.get()).isEqualTo(1);
        verify(repository, times(2)).insertIfAbsent(CONSUMER + ":" + eventId, CONSUMER, eventId.toString(), NOW);
    }

    @Test
    void executeOnce_actionReturnsFalse_recordsInboxAndSuppressesReplay() {
        UUID eventId = UUID.randomUUID();
        AtomicInteger executions = new AtomicInteger();
        stubInsertIfAbsentOncePerKey();

        boolean first = deduplicator.executeOnce(eventId, () -> {
            executions.incrementAndGet();
            return false;
        });
        boolean replay = deduplicator.executeOnce(eventId, () -> {
            executions.incrementAndGet();
            return true;
        });

        assertThat(first).isFalse();
        assertThat(replay).isFalse();
        assertThat(executions.get()).isEqualTo(1);
    }

    @Test
    void executeOnce_actionThrows_propagatesFailureAndAllowsRetryBeforeDeduplicatingSubsequentReplay() {
        UUID eventId = UUID.randomUUID();
        String expectedId = CONSUMER + ":" + eventId;
        AtomicInteger attempts = new AtomicInteger();
        when(repository.insertIfAbsent(expectedId, CONSUMER, eventId.toString(), NOW))
                .thenReturn(1, 1, 0);

        assertThatThrownBy(() -> deduplicator.executeOnce(eventId, () -> {
                    attempts.incrementAndGet();
                    throw new IllegalStateException("Transient persistence error");
                }))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Transient persistence error");

        boolean retried = deduplicator.executeOnce(eventId, () -> {
            attempts.incrementAndGet();
            return true;
        });
        boolean replayedAfterSuccess = deduplicator.executeOnce(eventId, () -> {
            attempts.incrementAndGet();
            return true;
        });

        assertThat(retried).isTrue();
        assertThat(replayedAfterSuccess).isFalse();
        assertThat(attempts.get()).isEqualTo(2);
    }

    @Test
    void executeOnce_distinctEvents_areDeduplicatedIndependently() {
        UUID firstEventId = UUID.randomUUID();
        UUID secondEventId = UUID.randomUUID();
        AtomicInteger firstExecutions = new AtomicInteger();
        AtomicInteger secondExecutions = new AtomicInteger();
        stubInsertIfAbsentOncePerKey();

        assertThat(deduplicator.executeOnce(firstEventId, () -> {
                    firstExecutions.incrementAndGet();
                    return true;
                }))
                .isTrue();
        assertThat(deduplicator.executeOnce(secondEventId, () -> {
                    secondExecutions.incrementAndGet();
                    return true;
                }))
                .isTrue();
        assertThat(deduplicator.executeOnce(firstEventId, () -> {
                    firstExecutions.incrementAndGet();
                    return true;
                }))
                .isFalse();

        assertThat(firstExecutions.get()).isEqualTo(1);
        assertThat(secondExecutions.get()).isEqualTo(1);
    }

    @Test
    void conditionalActivation_registersBeanOnlyWhenInboxEnabled() {
        ApplicationContextRunner contextRunner = new ApplicationContextRunner()
                .withBean(InboxService.class, () -> mock(InboxService.class))
                .withUserConfiguration(NotificationInboxDeduplicator.class);

        contextRunner.withPropertyValues("platform.messaging.inbox.enabled=true").run(context -> {
            assertThat(context).hasSingleBean(NotificationInboxDeduplicator.class);
            assertThat(context).hasSingleBean(NotificationEventDeduplicator.class);
        });

        contextRunner.withPropertyValues("platform.messaging.inbox.enabled=false").run(context -> {
            assertThat(context).doesNotHaveBean(NotificationInboxDeduplicator.class);
            assertThat(context).doesNotHaveBean(NotificationEventDeduplicator.class);
        });
    }

    private void stubInsertIfAbsentOncePerKey() {
        Set<String> claimed = new HashSet<>();
        when(repository.insertIfAbsent(anyString(), anyString(), anyString(), any(Instant.class)))
                .thenAnswer(invocation -> {
                    String consumer = invocation.getArgument(1);
                    String eventId = invocation.getArgument(2);
                    return claimed.add(consumer + ":" + eventId) ? 1 : 0;
                });
    }
}
