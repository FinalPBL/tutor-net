package com.tutornet.review.adapter.out.http;

import static com.tutornet.review.domain.ReviewFailure.Kind.DEPENDENCY_UNAVAILABLE;

import com.tutornet.review.application.port.out.ReviewEligibility;
import com.tutornet.review.domain.ReviewFailure;
import java.net.URI;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

/** Opt-in proposed integration. No default endpoint is assumed to exist in Scheduling. */
@Component
public class HttpReviewEligibility implements ReviewEligibility {
    private final RestClient client;
    private final String endpoint;
    private final String token;

    public HttpReviewEligibility(
            RestClient platformRestClient,
            @Value("${review.eligibility.url:}") String endpoint,
            @Value("${review.eligibility.token:}") String token) {
        this.client = platformRestClient;
        this.endpoint = endpoint;
        this.token = token;
    }

    public Evidence verify(UUID relationshipId) {
        if (endpoint.isBlank() || token.isBlank()) throw unavailable();
        try {
            URI uri = UriComponentsBuilder.fromUriString(endpoint)
                    .queryParam("learningRelationshipId", relationshipId)
                    .build()
                    .toUri();
            var result = client.get()
                    .uri(uri)
                    .headers(h -> h.setBearerAuth(token))
                    .retrieve()
                    .body(Evidence.class);
            if (result == null) throw unavailable();
            return result;
        } catch (RuntimeException ex) {
            throw unavailable();
        }
    }

    private ReviewFailure unavailable() {
        return new ReviewFailure(DEPENDENCY_UNAVAILABLE, "Completed-session eligibility could not be verified");
    }
}
