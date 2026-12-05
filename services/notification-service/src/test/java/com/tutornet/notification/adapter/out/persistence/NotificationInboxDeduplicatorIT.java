package com.tutornet.notification.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tutornet.notification.application.port.out.NotificationEventDeduplicator;
import com.tutornet.notification.platform.persistence.inbox.InboxEventRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = "platform.messaging.inbox.enabled=true")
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
}
