package com.tutornet.socialgraph.application.port.out;

import com.tutornet.socialgraph.domain.SocialPair;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface SocialGraphRepository {
    void lockPair(SocialPair pair);

    boolean addFollow(UUID followerUserId, UUID followedUserId, Instant createdAt);

    boolean removeFollow(UUID followerUserId, UUID followedUserId);

    boolean existsFollow(UUID followerUserId, UUID followedUserId);

    ProjectionState followProjectionState(UUID followerUserId, UUID followedUserId);

    boolean addConnection(SocialPair pair, Instant createdAt);

    boolean removeConnection(SocialPair pair);

    boolean existsConnection(SocialPair pair);

    ProjectionState connectionProjectionState(SocialPair pair);

    UserPage findFollowers(UUID userId, int page, int size);

    UserPage findFollowing(UUID userId, int page, int size);

    UserPage findConnections(UUID userId, int page, int size);

    record UserPage(List<UUID> items, int page, int size, boolean hasNext) {}

    record ProjectionState(boolean exists, long revision) {}
}
