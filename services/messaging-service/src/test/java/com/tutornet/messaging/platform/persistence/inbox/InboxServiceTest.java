package com.tutornet.messaging.platform.persistence.inbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class InboxServiceTest {

    @Mock
    private InboxEventRepository repository;

    private Clock clock;
    private Instant now;
    private InboxService service;

    @BeforeEach
    void setUp() {
        now = Instant.parse("2026-09-10T12:00:00Z");
        clock = Clock.fixed(now, ZoneId.of("UTC"));
        service = new InboxService(repository, clock);
    }

    @Test
    void executeOnce_FirstTime_ExecutesActionAndReturnsTrue() {
        UUID eventId = UUID.randomUUID();
        String consumer = "order-service";
        String expectedId = consumer + ":" + eventId;
        AtomicBoolean actionRan = new AtomicBoolean(false);

        when(repository.insertIfAbsent(anyString(), anyString(), anyString(), any(Instant.class)))
                .thenReturn(1);

        boolean executed = service.executeOnce(consumer, eventId, () -> actionRan.set(true));

        assertThat(executed).isTrue();
        assertThat(actionRan.get()).isTrue();
        verify(repository).insertIfAbsent(expectedId, consumer, eventId.toString(), now);
    }

    @Test
    void executeOnce_DuplicateExistsById_ReturnsFalseAndSkipsAction() {
        UUID eventId = UUID.randomUUID();
        String consumer = "order-service";
        String expectedId = consumer + ":" + eventId;
        AtomicBoolean actionRan = new AtomicBoolean(false);

        when(repository.insertIfAbsent(anyString(), anyString(), anyString(), any(Instant.class)))
                .thenReturn(0);

        boolean executed = service.executeOnce(consumer, eventId, () -> actionRan.set(true));

        assertThat(executed).isFalse();
        assertThat(actionRan.get()).isFalse();
        verify(repository).insertIfAbsent(expectedId, consumer, eventId.toString(), now);
    }

    @Test
    void executeOnce_AtomicInsertConflict_ReturnsFalseAndSkipsAction() {
        UUID eventId = UUID.randomUUID();
        String consumer = "order-service";
        String expectedId = consumer + ":" + eventId;
        AtomicBoolean actionRan = new AtomicBoolean(false);

        when(repository.insertIfAbsent(anyString(), anyString(), anyString(), any(Instant.class)))
                .thenReturn(0);

        boolean executed = service.executeOnce(consumer, eventId, () -> actionRan.set(true));

        assertThat(executed).isFalse();
        assertThat(actionRan.get()).isFalse();
    }

    @Test
    void executeOnce_ActionThrowsException_PropagatesException() {
        UUID eventId = UUID.randomUUID();
        String consumer = "order-service";
        String expectedId = consumer + ":" + eventId;

        when(repository.insertIfAbsent(anyString(), anyString(), anyString(), any(Instant.class)))
                .thenReturn(1);

        assertThatThrownBy(() -> service.executeOnce(consumer, eventId, () -> {
                    throw new IllegalStateException("Business failure");
                }))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Business failure");
    }

    @Test
    void purgeProcessedOlderThan_DeletesOlderRecords() {
        Instant cutoff = now.minus(Duration.ofDays(7));
        when(repository.deleteByProcessedAtBefore(eq(cutoff))).thenReturn(15);

        int count = service.purgeProcessedOlderThan(Duration.ofDays(7));

        assertThat(count).isEqualTo(15);
        verify(repository).deleteByProcessedAtBefore(cutoff);
    }
}
