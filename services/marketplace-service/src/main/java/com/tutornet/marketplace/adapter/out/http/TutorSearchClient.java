package com.tutornet.marketplace.adapter.out.http;

import com.fasterxml.jackson.databind.JsonNode;
import com.tutornet.marketplace.application.port.out.TutorSearchPort;
import com.tutornet.marketplace.application.usecase.MatchingDependencyUnavailableException;
import com.tutornet.marketplace.platform.configuration.MatchingProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

@Component
public class TutorSearchClient implements TutorSearchPort {
    private final RestClient client;
    private final MatchingProperties properties;

    public TutorSearchClient(RestClient client, MatchingProperties properties) {
        this.client = client;
        this.properties = properties;
    }

    @Override
    public JsonNode search(JsonNode opportunity, String bearerToken) {
        if (properties.searchBaseUrl().isBlank()) {
            throw new MatchingDependencyUnavailableException("search");
        }
        UriComponentsBuilder uri = UriComponentsBuilder
                .fromUriString(properties.searchBaseUrl() + "/api/v1/search/tutors")
                .queryParam("subjectId", text(opportunity, "subjectId"))
                .queryParam("gradeId", text(opportunity, "gradeId"))
                .queryParam("size", 100)
                .queryParam("sort", "id");
        String mode = text(opportunity, "teachingMode");
        if (!mode.isBlank() && !"BOTH".equals(mode)) uri.queryParam("mode", mode);
        try {
            return client.get().uri(uri.build(true).toUri())
                    .header(HttpHeaders.AUTHORIZATION, bearerToken)
                    .retrieve().body(JsonNode.class);
        } catch (RuntimeException ex) {
            throw new MatchingDependencyUnavailableException("search", ex);
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isValueNode() ? value.asText() : "";
    }
}
