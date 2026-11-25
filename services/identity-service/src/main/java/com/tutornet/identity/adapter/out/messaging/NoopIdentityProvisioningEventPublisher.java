package com.tutornet.identity.adapter.out.messaging;

import com.tutornet.identity.application.port.out.IdentityProvisioningEventPublisher;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Keeps the integration disabled without changing registration behavior. */
@Component
@ConditionalOnProperty(name = "identity.provisioning.enabled", havingValue = "false", matchIfMissing = true)
public final class NoopIdentityProvisioningEventPublisher implements IdentityProvisioningEventPublisher {
    @Override
    public void publish(UUID userId, UUID causationId) {}
}
