package com.tutornet.scheduling.adapter.out.http;

import com.tutornet.scheduling.application.port.out.LearningRelationshipVerifier;
import com.tutornet.scheduling.domain.SchedulingFailure;
import java.net.URI;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

/** Marketplace relationship verification is explicit configuration, never a local allow-list. */
@Component
public class HttpLearningRelationshipVerifier implements LearningRelationshipVerifier {
    private final RestClient client;
    private final String endpoint;
    private final String token;

    public HttpLearningRelationshipVerifier(
            RestClient platformRestClient,
            @Value("${scheduling.relationship-verifier.url:}") String endpoint,
            @Value("${scheduling.relationship-verifier.token:}") String token) {
        this.client = platformRestClient;
        this.endpoint = endpoint;
        this.token = token;
    }

    @Override
    public Evidence verify(UUID relationshipId) {
        if (endpoint.isBlank() || token.isBlank()) throw unavailable();
        try {
            URI uri = UriComponentsBuilder.fromUriString(endpoint)
                    .pathSegment(relationshipId.toString())
                    .build()
                    .toUri();
            Evidence result = client.get()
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

    private SchedulingFailure unavailable() {
        return new SchedulingFailure(
                SchedulingFailure.Kind.DEPENDENCY_UNAVAILABLE, "Learning relationship could not be verified");
    }
}
