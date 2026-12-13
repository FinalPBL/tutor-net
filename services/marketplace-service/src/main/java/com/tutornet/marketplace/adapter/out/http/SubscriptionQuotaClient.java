package com.tutornet.marketplace.adapter.out.http;

import com.tutornet.marketplace.application.port.out.QuotaEntitlementPort;
import com.tutornet.marketplace.platform.configuration.SubscriptionClientProperties;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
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
        client.post()
                .uri("/api/v1/subscriptions/me/quota-consumptions")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + currentBearerToken())
                .header("Idempotency-Key", requestId.toString())
                .body(Map.of("capability", "MARKETPLACE", "resourceType", resourceType, "resourceId", resourceId))
                .retrieve()
                .toBodilessEntity();
        return true;
    }

    @Override
    public boolean compensate(UUID userId, UUID requestId, String resourceType, UUID resourceId) {
        client.post()
                .uri("/api/v1/subscriptions/me/quota-consumptions/{requestId}/compensation", requestId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + currentBearerToken())
                .retrieve()
                .toBodilessEntity();
        return true;
    }

    private String currentBearerToken() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwt)) {
            throw new IllegalStateException("A validated bearer token is required for Subscription quota calls");
        }
        return jwt.getToken().getTokenValue();
    }
}
