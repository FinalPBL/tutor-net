package com.tutornet.socialgraph.domain;

import java.util.Objects;
import java.util.UUID;

public record SocialPair(UUID userAId, UUID userBId) {
    public SocialPair {
        Objects.requireNonNull(userAId, "userAId");
        Objects.requireNonNull(userBId, "userBId");
        if (userAId.equals(userBId)) {
            throw new SelfFollowException();
        }
        if (userAId.toString().compareTo(userBId.toString()) > 0) {
            UUID swap = userAId;
            userAId = userBId;
            userBId = swap;
        }
    }

    public static SocialPair between(UUID first, UUID second) {
        return new SocialPair(first, second);
    }

    public String lockKey() {
        return userAId + ":" + userBId;
    }
}
