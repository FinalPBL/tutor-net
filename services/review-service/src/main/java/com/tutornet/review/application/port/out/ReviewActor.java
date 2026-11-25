package com.tutornet.review.application.port.out;

import java.util.UUID;

public interface ReviewActor {
    Actor current();

    record Actor(UUID userId, boolean admin) {}
}
