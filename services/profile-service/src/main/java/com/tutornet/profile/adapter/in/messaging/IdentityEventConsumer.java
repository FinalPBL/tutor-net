package com.tutornet.profile.adapter.in.messaging;

import com.tutornet.profile.application.port.in.ProvisioningServicePort;
import com.tutornet.profile.application.port.in.command.CreatedEvent;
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
        CreatedEvent created = null;
        ProvisionedEvent provisioned = null;
        try {
            var envelope = json.readValue(
                    record.value(),
                    new tools.jackson.core.type.TypeReference<
                            com.tutornet.profile.platform.messaging.EventEnvelope<
                                    tools.jackson.databind.JsonNode>>() {});
            if ("identity.user.created".equals(envelope.eventType())) {
                var event = json.readValue(
                        record.value(),
                        new tools.jackson.core.type.TypeReference<
                                com.tutornet.profile.platform.messaging.EventEnvelope<CreatedEvent.Data>>() {});
                created = new CreatedEvent(
                        event.eventId(),
                        event.eventType(),
                        event.eventVersion(),
                        event.producer(),
                        event.traceId(),
                        event.occurredAt(),
                        event.correlationId(),
                        event.causationId(),
                        event.payload());
                created.validate(record.key());
            } else if ("identity.user.provisioned".equals(envelope.eventType())) {
                var event = json.readValue(
                        record.value(),
                        new tools.jackson.core.type.TypeReference<
                                com.tutornet.profile.platform.messaging.EventEnvelope<ProvisionedEvent.Data>>() {});
                provisioned = new ProvisionedEvent(
                        event.eventId(),
                        event.eventType(),
                        event.eventVersion(),
                        event.producer(),
                        event.traceId(),
                        event.occurredAt(),
                        event.correlationId(),
                        event.causationId(),
                        event.payload());
                provisioned.validate(record.key());
            } else throw new InvalidEventException();
        } catch (Exception e) {
            if (e instanceof InvalidEventException invalid) throw invalid;
            throw new InvalidEventException();
        }
        if (created != null) service.provision(created);
        else service.provision(provisioned);
    }
}
