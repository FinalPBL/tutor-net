package com.tutornet.socialgraph.application.port.in;

import java.util.List;
import java.util.UUID;

public interface SocialGraphQueryPort {
    UserPage followers(UUID actorId, int page, int size);

    UserPage following(UUID actorId, int page, int size);

    UserPage connections(UUID actorId, int page, int size);

    record UserPage(List<UUID> items, int page, int size, boolean hasNext) {}
}
