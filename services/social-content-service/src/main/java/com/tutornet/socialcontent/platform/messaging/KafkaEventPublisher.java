package com.tutornet.socialcontent.platform.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.concurrent.TimeUnit;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "platform.messaging.kafka", name = "enabled", havingValue = "true")
public class KafkaEventPublisher {
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    public KafkaEventPublisher(KafkaTemplate<String, String> kafkaTemplate, ObjectMapper objectMapper) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    public void publish(String topic, String key, EventEnvelope<?> event) {
        try {
            publishRaw(topic, key, objectMapper.writeValueAsString(event));
        } catch (Exception ex) {
            throw new IllegalStateException("Kafka publish failed", ex);
        }
    }

    /** Publishes an already serialized outbox payload without parsing or reserializing it. */
    public void publishRaw(String topic, String key, String payload) {
        try {
            kafkaTemplate.send(topic, key, payload).get(10, TimeUnit.SECONDS);
        } catch (Exception ex) {
            throw new IllegalStateException("Kafka publish failed", ex);
        }
    }
}
