package com.tutornet.socialgraph.application.port.in;

import java.util.UUID;

public interface FollowServicePort {
    FollowResult follow(UUID followerUserId, UUID followedUserId);

    FollowResult unfollow(UUID followerUserId, UUID followedUserId);

    boolean isConnected(UUID firstUserId, UUID secondUserId);

    record FollowResult(boolean changed, boolean connected) {}
}
