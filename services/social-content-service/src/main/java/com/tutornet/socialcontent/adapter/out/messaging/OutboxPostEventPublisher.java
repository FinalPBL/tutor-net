package com.tutornet.socialcontent.adapter.out.messaging;

import com.tutornet.socialcontent.application.port.out.PostEventPublisher;
import com.tutornet.socialcontent.application.port.out.SocialContentRepository.Post;
import com.tutornet.socialcontent.platform.messaging.EventEnvelopeFactory;
import com.tutornet.socialcontent.platform.persistence.outbox.OutboxService;
import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class OutboxPostEventPublisher implements PostEventPublisher {
    private final EventEnvelopeFactory envelopes;
    private final OutboxService outbox;
    private final String topic;

    public OutboxPostEventPublisher(
            EventEnvelopeFactory envelopes,
            OutboxService outbox,
            @Value("${social-content.events-topic}") String topic) {
        this.envelopes = envelopes;
        this.outbox = outbox;
        this.topic = topic;
    }

    @Override
    public void created(Post post) {
        publish(
                "PostCreated",
                post.id(),
                new PostSnapshot(
                        post.id(),
                        post.authorId(),
                        post.content(),
                        post.imageObjectKey(),
                        post.status(),
                        post.createdAt(),
                        post.updatedAt()));
    }

    @Override
    public void updated(Post post) {
        publish(
                "PostUpdated",
                post.id(),
                new PostSnapshot(
                        post.id(),
                        post.authorId(),
                        post.content(),
                        post.imageObjectKey(),
                        post.status(),
                        post.createdAt(),
                        post.updatedAt()));
    }

    @Override
    public void hidden(UUID id, UUID authorId, Instant updatedAt) {
        publish("PostHidden", id, new PostHidden(id, authorId, "HIDDEN", updatedAt));
    }

    @Override
    public void deleted(UUID id, UUID authorId, Instant deletedAt) {
        publish("PostDeleted", id, new PostDeleted(id, authorId, deletedAt));
    }

    private void publish(String type, UUID id, Object payload) {
        outbox.enqueue(topic, id.toString(), envelopes.create(type, 1, null, payload));
    }

    public record PostSnapshot(
            UUID postId,
            UUID authorUserId,
            String content,
            String imageObjectKey,
            String status,
            Instant createdAt,
            Instant updatedAt) {}

    public record PostHidden(UUID postId, UUID authorUserId, String status, Instant updatedAt) {}

    public record PostDeleted(UUID postId, UUID authorUserId, Instant deletedAt) {}
}
