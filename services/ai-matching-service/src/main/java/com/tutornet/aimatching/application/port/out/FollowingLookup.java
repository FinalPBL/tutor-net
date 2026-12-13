package com.tutornet.aimatching.application.port.out;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface FollowingLookup {
    Optional<Set<UUID>> findFollowing(String bearerToken);
}
