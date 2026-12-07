package com.tutornet.notification.application.port.out;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface PushTokenStore {
    UUID register(UUID userId, String token, String platform, Instant now);
    boolean remove(UUID userId, UUID deviceId);
    boolean removeToken(String token);
    List<String> tokensFor(UUID userId);
}
