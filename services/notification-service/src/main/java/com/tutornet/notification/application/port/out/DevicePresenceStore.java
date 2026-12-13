package com.tutornet.notification.application.port.out;

import java.time.Instant;
import java.util.UUID;

/** Short-lived, per-device-session view state used only to suppress redundant operating-system pushes. */
public interface DevicePresenceStore {
    void update(UUID userId, UUID deviceId, UUID sessionId, UUID activeConversationId, Instant now);

    boolean isViewing(UUID userId, UUID deviceId, UUID conversationId, Instant now);
}
