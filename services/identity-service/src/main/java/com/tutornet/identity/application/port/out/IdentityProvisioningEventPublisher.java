package com.tutornet.identity.application.port.out;

import java.util.UUID;

/**
 * Publishes the Profile user-created contract after an Identity-owned mutation.
 *
 * <p>The caller must invoke this port from the same transaction as the business mutation. This
 * port deliberately does not select a lifecycle trigger or derive profile data.
 */
public interface IdentityProvisioningEventPublisher {
    void publish(UUID userId, UUID causationId);
}
