package com.tutornet.socialgraph.application.port.in;

import java.util.UUID;

public interface ApplySocialGraphProjectionPort {
    void apply(UUID eventId, String eventType, UUID firstUserId, UUID secondUserId);
}
