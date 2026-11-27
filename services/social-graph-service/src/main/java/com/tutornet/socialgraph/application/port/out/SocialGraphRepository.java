package com.tutornet.socialgraph.application.port.out;

import com.tutornet.socialgraph.domain.SocialPair;
import java.time.Instant;
import java.util.UUID;

public interface SocialGraphRepository {
    void lockPair(SocialPair pair);

    boolean addFollow(UUID followerUserId, UUID followedUserId, Instant createdAt);

    boolean removeFollow(UUID followerUserId, UUID followedUserId);

    boolean existsFollow(UUID followerUserId, UUID followedUserId);

    boolean addConnection(SocialPair pair, Instant createdAt);

    boolean removeConnection(SocialPair pair);

    boolean existsConnection(SocialPair pair);
}
