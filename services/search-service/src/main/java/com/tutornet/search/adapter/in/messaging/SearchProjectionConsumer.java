package com.tutornet.search.adapter.in.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.search.adapter.projection.ProjectionCodec;
import com.tutornet.search.application.port.in.ProjectionOperations;
import com.tutornet.search.domain.ProjectionSource;
import java.time.Instant;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;

public class SearchProjectionConsumer {
    private final ObjectMapper json;
    private final ProjectionCodec codec;
    private final ProjectionOperations operations;

    public SearchProjectionConsumer(ObjectMapper json, ProjectionCodec codec, ProjectionOperations operations) {
        this.json = json;
        this.codec = codec;
        this.operations = operations;
    }

    @KafkaListener(
            topics = {
                "search.profile.v1",
                "search.skills.v1",
                "search.availability.v1",
                "search.reputation.v1",
                "search.opportunity.v1"
            },
            groupId = "${search.kafka.group-id:search-projection-v1}",
            containerFactory = "searchKafkaListenerFactory")
    public void consume(ConsumerRecord<String, String> record) {
        try {
            if (record.value() == null || record.value().length() > 1_000_000)
                throw new IllegalArgumentException("Invalid event size");
            var event = json.readTree(record.value());
            if (!event.path("eventVersion").isIntegralNumber()
                    || !event.path("eventVersion").canConvertToInt()
                    || event.path("eventVersion").asInt() != 1)
                throw new IllegalArgumentException("Unsupported event schema version");
            UUID.fromString(event.path("eventId").asText());
            Instant.parse(event.path("occurredAt").asText());
            ProjectionSource source = null;
            for (var candidate : ProjectionSource.values())
                if (candidate.topic().equals(record.topic())) source = candidate;
            if (source == null
                    || !source.producer().equals(event.path("producer").asText())
                    || !source.eventType().equals(event.path("eventType").asText()))
                throw new IllegalArgumentException("Event route mismatch");
            var change = codec.decode(source, event.path("payload"));
            if (!change.id().toString().equals(record.key())) throw new IllegalArgumentException("Kafka key mismatch");
            operations.apply(change);
        } catch (java.io.IOException | java.time.DateTimeException e) {
            throw new IllegalArgumentException("Invalid event JSON", e);
        }
    }
}
