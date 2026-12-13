package com.tutornet.notification.application.port.out;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface PushTokenStore {
    record TokenRegistration(UUID id, UUID userId, String token) {}

    UUID register(UUID userId, String token, String platform, Instant now);

    boolean remove(UUID userId, UUID deviceId);

    boolean ownsDevice(UUID userId, UUID deviceId);

    boolean removeIfCurrent(TokenRegistration registration);

    List<TokenRegistration> registrationsFor(UUID userId);
}
