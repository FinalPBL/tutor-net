package com.tutornet.socialcontent.adapter.out.messaging;

import com.tutornet.socialcontent.application.port.out.PostEventPort;
import com.tutornet.socialcontent.domain.SocialContent.Post;
import com.tutornet.socialcontent.platform.messaging.EventEnvelopeFactory;
import com.tutornet.socialcontent.platform.persistence.outbox.OutboxService;
import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "platform.messaging.outbox", name = "enabled", havingValue = "true")
public class OutboxPostEventAdapter implements PostEventPort {
    private final OutboxService outbox;
    private final EventEnvelopeFactory envelopes;
    private final String topic;

    public OutboxPostEventAdapter(
            OutboxService outbox,
            EventEnvelopeFactory envelopes,
            @Value("${social-content.events.topic:social-content.events}") String topic) {
        this.outbox = outbox;
        this.envelopes = envelopes;
        this.topic = topic;
    }

    @Override
    public void postCreated(Post post) {
        enqueue("social-content.post.created.v1", post, post.status().name());
    }

    @Override
    public void postUpdated(Post post) {
        enqueue("social-content.post.updated.v1", post, post.status().name());
    }

    @Override
    public void postModerated(Post post) {
        enqueue("social-content.post.moderated.v1", post, post.status().name());
    }

    @Override
    public void postDeleted(Post post) {
        enqueue("social-content.post.deleted.v1", post, "DELETED");
    }

    @Override
    public void postEngagementUpdated(Post post) {
        enqueue("social-content.post.engagement-updated.v1", post, post.status().name());
    }

    private void enqueue(String eventType, Post post, String status) {
        PostPayload payload = new PostPayload(
                post.id(),
                post.authorUserId(),
                post.content(),
                post.imageObjectKey(),
                status,
                post.likeCount(),
                post.commentCount(),
                post.createdAt(),
                post.updatedAt());
        outbox.enqueue(topic, post.id().toString(), envelopes.create(eventType, 1, null, payload));
    }

    public record PostPayload(
            UUID postId,
            UUID authorUserId,
            String content,
            String imageObjectKey,
            String status,
            long likeCount,
            long commentCount,
            Instant createdAt,
            Instant updatedAt) {}
}
