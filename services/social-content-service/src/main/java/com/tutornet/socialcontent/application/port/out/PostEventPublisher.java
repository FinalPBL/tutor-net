package com.tutornet.socialcontent.application.port.out;

import java.time.Instant;
import java.util.UUID;

public interface PostEventPublisher {
    void created(SocialContentRepository.Post post);

    void updated(SocialContentRepository.Post post);

    void hidden(UUID postId, UUID authorId, Instant updatedAt);

    void deleted(UUID postId, UUID authorId, Instant deletedAt);
}
