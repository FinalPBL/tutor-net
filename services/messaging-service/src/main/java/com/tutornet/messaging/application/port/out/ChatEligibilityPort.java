package com.tutornet.messaging.application.port.out;

import java.util.UUID;

/** Who may start chatting: Marketplace today, Social Graph later. Throws DEPENDENCY_UNAVAILABLE on failure. */
public interface ChatEligibilityPort {
    boolean canChat(UUID userA, UUID userB);
}
