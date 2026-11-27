package com.tutornet.profile.adapter.out.messaging;

import com.tutornet.profile.application.port.out.EventJournal;
import com.tutornet.profile.domain.shared.ProfileChanged;
import com.tutornet.profile.domain.shared.TutorVerificationDecided;
import com.tutornet.profile.platform.messaging.EventEnvelopeFactory;
import com.tutornet.profile.platform.persistence.outbox.OutboxService;
import java.util.HashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "platform.messaging.outbox.enabled", havingValue = "true")
public class ProfileEventJournal implements EventJournal {
    private final OutboxService outbox;
    private final EventEnvelopeFactory factory;
    private final String topic;

    public ProfileEventJournal(
            OutboxService outbox,
            EventEnvelopeFactory factory,
            @Value("${profile.events-topic:profile.events.v1}") String topic) {
        this.outbox = outbox;
        this.factory = factory;
        this.topic = topic;
    }

    @Override
    public void append(ProfileChanged event) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("userId", event.userId());
        if (event.updatedAt() != null) {
            payload.put("displayName", event.displayName());
            payload.put("avatarUrl", event.avatarUrl());
            payload.put("updatedAt", event.updatedAt());
        }
        outbox.enqueue(
                topic,
                event.userId().toString(),
                factory.create(
                        event.kind() == ProfileChanged.Kind.RATE ? "profile.rate.changed" : "profile.changed",
                        1,
                        null,
                        payload));
    }

    @Override
    public void appendDecision(TutorVerificationDecided event) {
        outbox.enqueue(
                topic, event.userId().toString(), factory.create("profile.tutor.verification.decided", 1, null, event));
    }
}
