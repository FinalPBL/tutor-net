package com.tutornet.profile.adapter.in.messaging;

import com.tutornet.profile.application.port.in.ProvisioningServicePort;
import com.tutornet.profile.application.port.in.command.InvalidEventException;
import com.tutornet.profile.application.port.in.command.ProvisionedEvent;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
@ConditionalOnProperty(name = "platform.messaging.kafka.enabled", havingValue = "true")
public class IdentityEventConsumer {
    private final ObjectMapper json;
    private final ProvisioningServicePort service;

    public IdentityEventConsumer(ObjectMapper json, ProvisioningServicePort service) {
        this.json = json;
        this.service = service;
    }

    @KafkaListener(topics = "${profile.identity-topic}")
    public void consume(ConsumerRecord<String, String> record) {
        ProvisionedEvent event;
        try {
            var envelope = json.readValue(
                    record.value(),
                    new tools.jackson.core.type.TypeReference<
                            com.tutornet.profile.platform.messaging.EventEnvelope<ProvisionedEvent.Data>>() {});
            event = new ProvisionedEvent(
                    envelope.eventId(),
                    envelope.eventType(),
                    envelope.eventVersion(),
                    envelope.producer(),
                    envelope.traceId(),
                    envelope.occurredAt(),
                    envelope.correlationId(),
                    envelope.causationId(),
                    envelope.payload());
            if (event == null) throw new InvalidEventException();
            event.validate(record.key());
        } catch (Exception e) {
            throw new InvalidEventException();
        }
        service.provision(event);
    }
}
