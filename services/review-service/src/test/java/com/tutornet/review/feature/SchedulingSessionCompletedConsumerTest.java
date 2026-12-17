package com.tutornet.review.feature;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.review.adapter.in.messaging.SchedulingSessionCompletedConsumer;
import com.tutornet.review.application.port.out.CompletedSessionProjection;
import com.tutornet.review.platform.persistence.inbox.InboxService;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

class SchedulingSessionCompletedConsumerTest {
    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(ConsumerConfiguration.class)
            .withPropertyValues("platform.messaging.kafka.enabled=true");

    @Test
    void consumerStaysInactiveWhenInboxCapabilityIsDisabled() {
        contextRunner
                .withPropertyValues("platform.messaging.inbox.enabled=false")
                .run(context -> assertThat(context).doesNotHaveBean(SchedulingSessionCompletedConsumer.class));
    }

    @Test
    void consumerActivatesOnlyWhenInboxCapabilityIsEnabled() {
        contextRunner
                .withPropertyValues("platform.messaging.inbox.enabled=true")
                .run(context -> assertThat(context).hasSingleBean(SchedulingSessionCompletedConsumer.class));
    }

    @Test
    void acceptsContractEnvelopeAndDelegatesThroughInbox() {
        InboxService inbox = mock(InboxService.class);
        CompletedSessionProjection projection = mock(CompletedSessionProjection.class);
        doAnswer(invocation -> {
                    ((Runnable) invocation.getArgument(2)).run();
                    return true;
                })
                .when(inbox)
                .executeOnce(any(), any(), any());
        var consumer = new SchedulingSessionCompletedConsumer(new ObjectMapper(), projection, inbox);
        UUID session = UUID.randomUUID(),
                relationship = UUID.randomUUID(),
                learner = UUID.randomUUID(),
                tutor = UUID.randomUUID();
        String json = "{\"eventId\":\"" + UUID.randomUUID()
                + "\",\"eventType\":\"scheduling.session.completed.v1\",\"eventVersion\":1,"
                + "\"occurredAt\":\"2026-12-04T00:00:00Z\",\"producer\":\"scheduling-service\","
                + "\"traceId\":\"trace-1\",\"correlationId\":\"request-1\",\"causationId\":null,\"payload\":{"
                + "\"sessionId\":\"" + session + "\",\"relationshipId\":\"" + relationship
                + "\",\"learnerUserId\":\"" + learner + "\",\"tutorUserId\":\"" + tutor
                + "\",\"status\":\"COMPLETED\",\"startsAt\":\"2026-12-03T00:00:00Z\",\"endsAt\":\"2026-12-03T01:00:00Z\"}}";
        consumer.consume(new ConsumerRecord<>("scheduling.events.v1", 0, 0L, session.toString(), json));
        verify(projection)
                .recordCompletedSession(
                        session, relationship, learner, tutor, java.time.Instant.parse("2026-12-04T00:00:00Z"), 1);
    }

    @Test
    void rejectsWrongProducerOrVersionBeforeProjection() {
        InboxService inbox = mock(InboxService.class);
        var consumer = new SchedulingSessionCompletedConsumer(
                new ObjectMapper(), mock(CompletedSessionProjection.class), inbox);
        String json = "{\"eventId\":\"" + UUID.randomUUID()
                + "\",\"eventType\":\"scheduling.session.completed.v1\",\"eventVersion\":2,"
                + "\"occurredAt\":\"2026-12-04T00:00:00Z\",\"producer\":\"wrong-service\",\"payload\":{}}";
        assertThatThrownBy(() -> consumer.consume(new ConsumerRecord<>("scheduling.events.v1", 0, 0L, "x", json)))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(inbox);
    }

    @Test
    void rejectsCompletedEventWithNonCompletedPayloadStatus() {
        InboxService inbox = mock(InboxService.class);
        CompletedSessionProjection projection = mock(CompletedSessionProjection.class);
        var consumer = new SchedulingSessionCompletedConsumer(new ObjectMapper(), projection, inbox);
        UUID session = UUID.randomUUID(),
                relationship = UUID.randomUUID(),
                learner = UUID.randomUUID(),
                tutor = UUID.randomUUID();
        String json = "{\"eventId\":\"" + UUID.randomUUID()
                + "\",\"eventType\":\"scheduling.session.completed.v1\",\"eventVersion\":1,"
                + "\"occurredAt\":\"2026-12-04T00:00:00Z\",\"producer\":\"scheduling-service\",\"payload\":{"
                + "\"sessionId\":\"" + session + "\",\"relationshipId\":\"" + relationship
                + "\",\"learnerUserId\":\"" + learner + "\",\"tutorUserId\":\"" + tutor
                + "\",\"status\":\"CONFIRMED\"}}";

        assertThatThrownBy(() ->
                        consumer.consume(new ConsumerRecord<>("scheduling.events.v1", 0, 0L, session.toString(), json)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Invalid scheduling session completion event");
        verifyNoInteractions(inbox, projection);
    }

    @Configuration(proxyBeanMethods = false)
    @Import(SchedulingSessionCompletedConsumer.class)
    static class ConsumerConfiguration {
        @Bean
        ObjectMapper objectMapper() {
            return new ObjectMapper();
        }

        @Bean
        CompletedSessionProjection projection() {
            return mock(CompletedSessionProjection.class);
        }

        @Bean
        InboxService inbox() {
            return mock(InboxService.class);
        }
    }
}
