package com.tutornet.messaging.adapter.out.http;

import com.tutornet.messaging.application.port.out.ChatEligibilityPort;
import com.tutornet.messaging.domain.DomainException;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Marketplace's GET /internal/v1/chat-eligibility (API-MP-12). Forwards the caller's own JWT, which is what
 * Marketplace checks today. Any failure refuses the chat (fail-closed, BR-MS-03).
 */
@Component
public class MarketplaceChatEligibility implements ChatEligibilityPort {

    private final RestClient http;
    private final String baseUrl;

    public MarketplaceChatEligibility(
            RestClient platformRestClient, @Value("${messaging.marketplace-base-url}") String baseUrl) {
        this.http = platformRestClient;
        this.baseUrl = baseUrl;
    }

    @Override
    public boolean canChat(UUID userA, UUID userB) {
        try {
            Eligibility answer = http.get()
                    .uri(baseUrl + "/internal/v1/chat-eligibility?userA={a}&userB={b}", userA, userB)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + callerToken())
                    .retrieve()
                    .body(Eligibility.class);
            return answer != null && answer.eligible();
        } catch (RuntimeException e) {
            throw DomainException.unavailable("Could not check chat eligibility with Marketplace");
        }
    }

    private static String callerToken() {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken jwt) {
            return jwt.getToken().getTokenValue();
        }
        throw new IllegalStateException("No caller JWT to forward");
    }

    record Eligibility(boolean eligible) {}
}
