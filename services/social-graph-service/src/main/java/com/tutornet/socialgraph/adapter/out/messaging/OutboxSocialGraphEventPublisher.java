package com.tutornet.socialgraph.adapter.out.messaging;

import com.tutornet.socialgraph.application.port.out.SocialGraphEventPublisher;
import com.tutornet.socialgraph.platform.messaging.EventEnvelopeFactory;
import com.tutornet.socialgraph.platform.persistence.outbox.OutboxService;
import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class OutboxSocialGraphEventPublisher implements SocialGraphEventPublisher {
    private final EventEnvelopeFactory envelopes;
    private final OutboxService outbox;
    private final String topic;

    public OutboxSocialGraphEventPublisher(
            EventEnvelopeFactory envelopes, OutboxService outbox, @Value("${social-graph.events-topic}") String topic) {
        this.envelopes = envelopes;
        this.outbox = outbox;
        this.topic = topic;
    }

    @Override
    public void followCreated(UUID followerUserId, UUID followedUserId, Instant occurredAt) {
        publish(
                "social-graph.follow.created.v1",
                followerUserId + ":" + followedUserId,
                new FollowCreatedPayload(followerUserId, followedUserId, occurredAt));
    }

    @Override
    public void followRemoved(UUID followerUserId, UUID followedUserId, Instant occurredAt) {
        publish(
                "social-graph.follow.deleted.v1",
                followerUserId + ":" + followedUserId,
                new FollowDeletedPayload(followerUserId, followedUserId));
    }

    @Override
    public void connectionCreated(UUID userAId, UUID userBId, Instant occurredAt) {
        publish("social-graph.connection.created.v1", userAId + ":" + userBId, new ConnectionPayload(userAId, userBId));
    }

    @Override
    public void connectionRemoved(UUID userAId, UUID userBId, Instant occurredAt) {
        publish("social-graph.connection.deleted.v1", userAId + ":" + userBId, new ConnectionPayload(userAId, userBId));
    }

    private void publish(String eventType, String key, Object payload) {
        outbox.enqueue(topic, key, envelopes.create(eventType, 1, null, payload));
    }

    public record FollowCreatedPayload(UUID followerUserId, UUID followedUserId, Instant followedAt) {}

    public record FollowDeletedPayload(UUID followerUserId, UUID followedUserId) {}

    public record ConnectionPayload(UUID userAId, UUID userBId) {}
}
