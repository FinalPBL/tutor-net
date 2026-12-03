package com.tutornet.socialcontent.platform.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.tutornet.socialcontent.platform.context.RequestContext;
import com.tutornet.socialcontent.platform.context.RequestContextHolder;
import com.tutornet.socialcontent.platform.id.IdGenerator;
import com.tutornet.socialcontent.platform.id.RandomUuidGenerator;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EventEnvelopeTest {

    private ObjectMapper objectMapper;
    private IdGenerator idGenerator;
    private Clock clock;
    private EventEnvelopeFactory factory;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        idGenerator = new RandomUuidGenerator();
        clock = Clock.fixed(Instant.parse("2026-01-01T12:00:00Z"), ZoneId.of("UTC"));
        factory = new EventEnvelopeFactory(idGenerator, clock, "test-service");
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.clear();
    }

    @Test
    void testDirectEventEnvelopeCreationAndFields() {
        UUID eventId = UUID.randomUUID();
        UUID causationId = UUID.randomUUID();
        Instant now = Instant.now();

        EventEnvelope<String> envelope = new EventEnvelope<>(
                eventId, "ORDER_CREATED", 1, now, "order-service", "trace-123", "corr-456", causationId, "Order-999");

        assertThat(envelope.eventId()).isEqualTo(eventId);
        assertThat(envelope.eventType()).isEqualTo("ORDER_CREATED");
        assertThat(envelope.eventVersion()).isEqualTo(1);
        assertThat(envelope.occurredAt()).isEqualTo(now);
        assertThat(envelope.producer()).isEqualTo("order-service");
        assertThat(envelope.traceId()).isEqualTo("trace-123");
        assertThat(envelope.correlationId()).isEqualTo("corr-456");
        assertThat(envelope.causationId()).isEqualTo(causationId);
        assertThat(envelope.payload()).isEqualTo("Order-999");
    }

    @Test
    void testEventEnvelopeFactoryWithRequestContext() {
        RequestContextHolder.set(
                new RequestContext("req-1", "corr-factory-789", "trace-factory-123", "span-1", "user-1", "en"));

        UUID causationId = UUID.randomUUID();
        EventEnvelope<Map<String, String>> envelope =
                factory.create("USER_REGISTERED", 2, causationId, Map.of("email", "user@example.com"));

        assertThat(envelope.eventId()).isNotNull();
        assertThat(envelope.eventType()).isEqualTo("USER_REGISTERED");
        assertThat(envelope.eventVersion()).isEqualTo(2);
        assertThat(envelope.occurredAt()).isEqualTo(clock.instant());
        assertThat(envelope.producer()).isEqualTo("test-service");
        assertThat(envelope.traceId()).isEqualTo("trace-factory-123");
        assertThat(envelope.correlationId()).isEqualTo("corr-factory-789");
        assertThat(envelope.causationId()).isEqualTo(causationId);
        assertThat(envelope.payload()).containsEntry("email", "user@example.com");
    }

    @Test
    void testEventEnvelopeFactoryWithoutRequestContext() {
        UUID causationId = UUID.randomUUID();
        EventEnvelope<String> envelope = factory.create("ITEM_ADDED", 1, causationId, "item-42");

        assertThat(envelope.traceId()).isNull();
        assertThat(envelope.correlationId()).isNull();
        assertThat(envelope.causationId()).isEqualTo(causationId);
    }

    @Test
    void testJsonSerializationAndDeserialization() throws Exception {
        UUID eventId = UUID.randomUUID();
        UUID causationId = UUID.randomUUID();
        Instant timestamp = Instant.parse("2026-05-10T10:30:00Z");

        EventEnvelope<TestPayload> original = new EventEnvelope<>(
                eventId,
                "INVENTORY_UPDATED",
                1,
                timestamp,
                "inventory-service",
                "trace-json",
                "corr-json",
                causationId,
                new TestPayload("SKU-100", 50));

        String json = objectMapper.writeValueAsString(original);
        assertThat(json)
                .contains("INVENTORY_UPDATED")
                .contains("inventory-service")
                .contains("SKU-100");

        EventEnvelope<TestPayload> deserialized =
                objectMapper.readValue(json, new TypeReference<EventEnvelope<TestPayload>>() {});

        assertThat(deserialized.eventId()).isEqualTo(original.eventId());
        assertThat(deserialized.eventType()).isEqualTo(original.eventType());
        assertThat(deserialized.eventVersion()).isEqualTo(original.eventVersion());
        assertThat(deserialized.occurredAt()).isEqualTo(original.occurredAt());
        assertThat(deserialized.producer()).isEqualTo(original.producer());
        assertThat(deserialized.traceId()).isEqualTo(original.traceId());
        assertThat(deserialized.correlationId()).isEqualTo(original.correlationId());
        assertThat(deserialized.causationId()).isEqualTo(original.causationId());
        assertThat(deserialized.payload()).isEqualTo(original.payload());
    }

    record TestPayload(String sku, int quantity) {}
}
