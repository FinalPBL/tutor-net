package com.tutornet.review.adapter.out.http;

import static com.tutornet.review.domain.ReviewFailure.Kind.DEPENDENCY_UNAVAILABLE;

import com.tutornet.review.application.port.out.ReviewEligibility;
import com.tutornet.review.domain.ReviewFailure;
import java.net.URI;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

/** Opt-in proposed integration. No default endpoint is assumed to exist in Scheduling. */
@Component
public class HttpReviewEligibility implements ReviewEligibility {
    private final RestClient client;
    private final String endpoint;

    public HttpReviewEligibility(
            RestClient platformRestClient,
            @Value("${review.eligibility.url:}") String endpoint) {
        this.client = platformRestClient;
        this.endpoint = endpoint;
    }

    public Evidence verify(UUID relationshipId) {
        if (endpoint.isBlank()) throw unavailable();
        try {
            URI uri = UriComponentsBuilder.fromUriString(endpoint)
                    .queryParam("learningRelationshipId", relationshipId)
                    .build()
                    .toUri();
            var result = client.get()
                    .uri(uri)
                    .headers(h -> h.setBearerAuth(currentBearerToken()))
                    .retrieve()
                    .body(Evidence.class);
            if (result == null) throw unavailable();
            return result;
        } catch (RuntimeException ex) {
            throw unavailable();
        }
    }

    private String currentBearerToken() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwt)) throw unavailable();
        return jwt.getToken().getTokenValue();
    }

    private ReviewFailure unavailable() {
        return new ReviewFailure(DEPENDENCY_UNAVAILABLE, "Completed-session eligibility could not be verified");
    }
}
