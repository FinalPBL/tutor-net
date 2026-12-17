package com.tutornet.marketplace;

import com.tutornet.marketplace.application.port.out.QuotaEntitlementPort;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.context.annotation.Primary;

/** Imported only by tests that exercise real Kafka or Skill without a Subscription server. */
@TestComponent
@Primary
public final class MarketplaceTestQuota implements QuotaEntitlementPort {
    private record Request(UUID user, UUID requestId) {}

    private record Resource(String type, UUID id) {}

    private final Map<Request, Resource> consumed = new HashMap<>();

    @Override
    public synchronized boolean consume(UUID userId, UUID requestId, String resourceType, UUID resourceId) {
        Request request = new Request(userId, requestId);
        Resource resource = new Resource(resourceType, resourceId);
        Resource previous = consumed.putIfAbsent(request, resource);
        if (previous != null && !previous.equals(resource)) {
            throw new AssertionError("Quota request reused for a different resource");
        }
        return true;
    }

    @Override
    public synchronized boolean compensate(UUID userId, UUID requestId, String resourceType, UUID resourceId) {
        return consumed.remove(new Request(userId, requestId), new Resource(resourceType, resourceId));
    }

    public synchronized boolean consumedFor(UUID userId, String resourceType, UUID resourceId) {
        Resource expected = new Resource(resourceType, resourceId);
        return consumed.entrySet().stream()
                .anyMatch(entry ->
                        entry.getKey().user().equals(userId) && entry.getValue().equals(expected));
    }
}
