package com.tutornet.feed.application.port.out;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface ProfileAuthorPort {
    record Author(String displayName, String avatarUrl, Instant updatedAt) {}

    Optional<Author> find(UUID userId);
}
