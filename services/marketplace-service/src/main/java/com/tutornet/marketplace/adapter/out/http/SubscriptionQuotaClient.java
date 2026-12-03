package com.tutornet.marketplace.adapter.out.http;

import com.tutornet.marketplace.application.port.out.QuotaEntitlementPort;
import com.tutornet.marketplace.platform.configuration.SubscriptionClientProperties;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
@ConditionalOnProperty(prefix = "subscription-client", name = "enabled", havingValue = "true")
public class SubscriptionQuotaClient implements QuotaEntitlementPort {
    private final RestClient client;

    public SubscriptionQuotaClient(RestClient.Builder builder, SubscriptionClientProperties properties) {
        this.client = builder.baseUrl(properties.baseUrl()).build();
    }

    @Override
    public boolean consume(UUID userId, UUID requestId, String resourceType, UUID resourceId) {
        client.post().uri("/api/v1/subscriptions/{userId}/quota-consumptions", userId)
                .header("Idempotency-Key", requestId.toString())
                .body(Map.of("capability", "MARKETPLACE", "resourceType", resourceType, "resourceId", resourceId))
                .retrieve().toBodilessEntity();
        return true;
    }
}
