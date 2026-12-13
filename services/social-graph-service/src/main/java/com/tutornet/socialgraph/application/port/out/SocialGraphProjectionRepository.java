package com.tutornet.socialgraph.application.port.out;

import java.util.UUID;

public interface SocialGraphProjectionRepository {
    void applyFollow(UUID followerUserId, UUID followedUserId, boolean exists, long revision);

    void applyConnection(UUID userAId, UUID userBId, boolean exists, long revision);
}
