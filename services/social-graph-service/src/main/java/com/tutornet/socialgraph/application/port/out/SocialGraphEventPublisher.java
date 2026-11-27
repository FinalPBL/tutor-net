package com.tutornet.socialgraph.application.port.out;

import java.time.Instant;
import java.util.UUID;

public interface SocialGraphEventPublisher {
    void followCreated(UUID followerUserId, UUID followedUserId, Instant occurredAt);

    void followRemoved(UUID followerUserId, UUID followedUserId, Instant occurredAt);

    void connectionCreated(UUID userAId, UUID userBId, Instant occurredAt);

    void connectionRemoved(UUID userAId, UUID userBId, Instant occurredAt);
}
