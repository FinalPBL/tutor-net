package com.tutornet.notification.application.usecase;

import com.tutornet.notification.application.port.out.DevicePresenceStore;
import com.tutornet.notification.application.port.out.PushTokenStore;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** Authenticated device ownership boundary for ephemeral per-session view state. */
@Service
@ConditionalOnProperty(prefix = "notification.presence", name = "enabled", havingValue = "true")
public class DevicePresenceService {
    public static final class DeviceNotOwnedException extends RuntimeException {
        DeviceNotOwnedException() {
            super("Push device not found");
        }
    }

    private final PushTokenStore devices;
    private final DevicePresenceStore presence;
    private final Clock clock;

    public DevicePresenceService(PushTokenStore devices, DevicePresenceStore presence, Clock clock) {
        this.devices = devices;
        this.presence = presence;
        this.clock = clock;
    }

    public void update(UUID userId, UUID deviceId, UUID sessionId, UUID activeConversationId) {
        if (!devices.ownsDevice(userId, deviceId)) throw new DeviceNotOwnedException();
        presence.update(userId, deviceId, sessionId, activeConversationId, Instant.now(clock));
    }

    public void clear(UUID userId, UUID deviceId, UUID sessionId) {
        update(userId, deviceId, sessionId, null);
    }
}
