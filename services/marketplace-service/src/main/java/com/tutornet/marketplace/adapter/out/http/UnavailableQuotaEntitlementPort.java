package com.tutornet.marketplace.adapter.out.http;

import com.tutornet.marketplace.application.port.out.QuotaEntitlementPort;
import com.tutornet.marketplace.domain.DomainException;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Keeps Marketplace readable when Subscription quota is disabled without authorizing quota-consuming writes.
 */
@Component
@ConditionalOnProperty(prefix = "subscription-client", name = "enabled", havingValue = "false", matchIfMissing = true)
public class UnavailableQuotaEntitlementPort implements QuotaEntitlementPort {

    @Override
    public boolean consume(UUID userId, UUID requestId, String resourceType, UUID resourceId) {
        throw DomainException.unavailable(
                "Subscription quota entitlement is unavailable while SUBSCRIPTION_ENABLED=false");
    }

    @Override
    public boolean compensate(UUID userId, UUID requestId, String resourceType, UUID resourceId) {
        throw DomainException.unavailable(
                "Subscription quota entitlement is unavailable while SUBSCRIPTION_ENABLED=false");
    }
}
