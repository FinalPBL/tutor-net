package com.company.microservice.platform.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import tools.jackson.databind.ObjectMapper;

class KafkaEventPublisherTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(KafkaErrorHandlingConfiguration.class))
            .withUserConfiguration(KafkaEventPublisher.class)
            .withBean(ObjectMapper.class, () -> tools.jackson.databind.json.JsonMapper.builder()
                    .findAndAddModules()
                    .build());

    @Test
    void testKafkaDisabledByDefault() {
        contextRunner.run(context -> {
            assertThat(context).doesNotHaveBean(KafkaEventPublisher.class);
            assertThat(context).doesNotHaveBean(KafkaErrorHandlingConfiguration.class);
        });
    }

    @Test
    void testKafkaDisabledExplicitly() {
        contextRunner
                .withPropertyValues("platform.messaging.kafka.enabled=false")
                .run(context -> {
                    assertThat(context).doesNotHaveBean(KafkaEventPublisher.class);
                    assertThat(context).doesNotHaveBean(KafkaErrorHandlingConfiguration.class);
                });
    }

    @Test
    void testKafkaEnabled() {
        @SuppressWarnings("unchecked")
        KafkaTemplate<String, String> mockKafkaTemplate = mock(KafkaTemplate.class);

        contextRunner
                .withPropertyValues("platform.messaging.kafka.enabled=true")
                .withBean(KafkaTemplate.class, () -> mockKafkaTemplate)
                .run(context -> {
                    assertThat(context).hasSingleBean(KafkaEventPublisher.class);
                    assertThat(context).hasSingleBean(KafkaErrorHandlingConfiguration.class);
                });
    }

    @Test
    void testPublishSuccess() {
        @SuppressWarnings("unchecked")
        KafkaTemplate<String, String> mockKafkaTemplate = mock(KafkaTemplate.class);
        ObjectMapper objectMapper = tools.jackson.databind.json.JsonMapper.builder()
                .findAndAddModules()
                .build();
        KafkaEventPublisher publisher = new KafkaEventPublisher(mockKafkaTemplate, objectMapper);

        EventEnvelope<String> event = new EventEnvelope<>(
                UUID.randomUUID(),
                "TEST_EVENT",
                1,
                Instant.now(),
                "test-producer",
                "trace-1",
                "corr-1",
                UUID.randomUUID(),
                "test-payload");

        CompletableFuture<SendResult<String, String>> future = CompletableFuture.completedFuture(null);
        when(mockKafkaTemplate.send(eq("test-topic"), eq("key-123"), anyString()))
                .thenReturn(future);

        publisher.publish("test-topic", "key-123", event);

        verify(mockKafkaTemplate).send(eq("test-topic"), eq("key-123"), anyString());
    }

    @Test
    void publishRawPreservesStoredPayloadExactly() {
        @SuppressWarnings("unchecked")
        KafkaTemplate<String, String> mockKafkaTemplate = mock(KafkaTemplate.class);
        KafkaEventPublisher publisher = new KafkaEventPublisher(
                mockKafkaTemplate,
                tools.jackson.databind.json.JsonMapper.builder()
                        .findAndAddModules()
                        .build());
        String storedPayload = "{\"a\":1, \"b\": [2, 3]}";
        when(mockKafkaTemplate.send("test-topic", "key-123", storedPayload))
                .thenReturn(CompletableFuture.completedFuture(null));

        publisher.publishRaw("test-topic", "key-123", storedPayload);

        verify(mockKafkaTemplate).send("test-topic", "key-123", storedPayload);
    }

    @Test
    void testPublishFailureThrowsIllegalStateException() {
        @SuppressWarnings("unchecked")
        KafkaTemplate<String, String> mockKafkaTemplate = mock(KafkaTemplate.class);
        ObjectMapper objectMapper = tools.jackson.databind.json.JsonMapper.builder()
                .findAndAddModules()
                .build();
        KafkaEventPublisher publisher = new KafkaEventPublisher(mockKafkaTemplate, objectMapper);

        EventEnvelope<String> event = new EventEnvelope<>(
                UUID.randomUUID(),
                "TEST_EVENT",
                1,
                Instant.now(),
                "test-producer",
                "trace-1",
                "corr-1",
                UUID.randomUUID(),
                "test-payload");

        CompletableFuture<SendResult<String, String>> future = new CompletableFuture<>();
        future.completeExceptionally(new RuntimeException("Connection refused"));
        when(mockKafkaTemplate.send(eq("test-topic"), eq("key-123"), anyString()))
                .thenReturn(future);

        assertThatThrownBy(() -> publisher.publish("test-topic", "key-123", event))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Kafka publish failed");
    }
}
