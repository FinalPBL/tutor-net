package com.tutornet.search.feature;

import static com.tutornet.search.support.SearchFixtures.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.tutornet.search.adapter.in.messaging.*;
import com.tutornet.search.adapter.projection.ProjectionCodec;
import com.tutornet.search.application.port.in.ProjectionOperations;
import com.tutornet.search.domain.*;
import java.time.Instant;
import java.util.*;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;

class SearchConsumersTest {
    private final com.fasterxml.jackson.databind.ObjectMapper json = JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .disable(com.fasterxml.jackson.databind.SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .build();
    private final ProjectionOperations operations = mock(ProjectionOperations.class);
    private final SearchProjectionConsumer consumer =
            new SearchProjectionConsumer(json, new ProjectionCodec(json), operations);

    @Test
    void invalidVersionsRoutesAndKeysNeverReachProjection() throws Exception {
        for (var mutation : List.of(
                Map.<String, Object>of("eventVersion", 2),
                Map.<String, Object>of("eventVersion", 4294967297L),
                Map.<String, Object>of("eventVersion", 1.5),
                Map.<String, Object>of("producer", "identity-service"),
                Map.<String, Object>of("eventType", "profile.changed"),
                Map.<String, Object>of("occurredAt", "invalid"),
                Map.<String, Object>of("eventId", "invalid"))) {
            var event = event();
            event.putAll(mutation);
            assertThatThrownBy(
                            () -> consumer.consume(record(ProjectionSource.PROFILE.topic(), TUTOR.toString(), event)))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        assertThatThrownBy(() -> consumer.consume(record("profile.events.v1", TUTOR.toString(), event())))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> consumer.consume(record(ProjectionSource.PROFILE.topic(), SECOND.toString(), event())))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> consumer.consume(
                        new ConsumerRecord<>(ProjectionSource.PROFILE.topic(), 0, 0, TUTOR.toString(), null)))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(operations);
    }

    @Test
    void validVersionedEventsUseTheirSourceRevision() throws Exception {
        consumer.consume(record(ProjectionSource.PROFILE.topic(), TUTOR.toString(), event()));
        verify(operations).apply(new ProjectionChange(TUTOR, ProjectionSource.PROFILE, 7, profile()));
    }

    @Test
    void legacyNotificationsOnlyTriggerRefetchForTheActualProfileContract() throws Exception {
        var legacy = new ProfileNotificationConsumer(json, operations);
        for (String type : List.of("profile.changed", "profile.rate.changed")) {
            var event = event();
            event.put("eventType", type);
            event.put("payload", Map.of("userId", TUTOR));
            legacy.consume(record("profile.events.v1", TUTOR.toString(), event));
        }
        verify(operations, times(2)).refreshProfile(TUTOR);
        reset(operations);
        assertThatThrownBy(() -> legacy.consume(record("profile.events.v1", TUTOR.toString(), event())))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(operations);
    }

    @Test
    void skipsTutorVerificationDecisionsOwnedByIdentity() throws Exception {
        var event = event();
        event.put("eventType", "profile.tutor.verification.decided");
        new ProfileNotificationConsumer(json, operations).consume(record("profile.events.v1", TUTOR.toString(), event));
        verifyNoInteractions(operations);
    }

    private Map<String, Object> event() {
        return new HashMap<>(Map.of(
                "eventId",
                UUID.randomUUID(),
                "eventVersion",
                1,
                "eventType",
                ProjectionSource.PROFILE.eventType(),
                "occurredAt",
                Instant.now(),
                "producer",
                "profile-service",
                "payload",
                Map.of("id", TUTOR, "revision", 7, "snapshot", profile())));
    }

    private ConsumerRecord<String, String> record(String topic, String key, Object body) throws Exception {
        return new ConsumerRecord<>(topic, 0, 0, key, json.writeValueAsString(body));
    }
}
