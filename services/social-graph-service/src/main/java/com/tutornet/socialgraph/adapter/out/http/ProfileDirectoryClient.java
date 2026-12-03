package com.tutornet.socialgraph.adapter.out.http;

import com.tutornet.socialgraph.application.port.out.VisibleProfiles;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
@ConditionalOnProperty(prefix = "social-graph.neo4j", name = "enabled", havingValue = "true")
public class ProfileDirectoryClient implements VisibleProfiles {
    private final RestClient client;
    private final String endpoint;

    public ProfileDirectoryClient(RestClient client, @Value("${social-graph.profile-url:}") String endpoint) {
        this.client = client;
        this.endpoint = endpoint;
    }

    @Override
    public List<ProfileCard> lookup(List<UUID> ids) {
        if (endpoint.isBlank()) throw new IllegalStateException("Profile directory endpoint is not configured");
        var auth = (JwtAuthenticationToken) SecurityContextHolder.getContext().getAuthentication();
        var cards = client.post()
                .uri(endpoint + "/api/v1/profiles/directory/lookup")
                .headers(headers -> headers.setBearerAuth(auth.getToken().getTokenValue()))
                .body(Map.of("userIds", ids))
                .retrieve()
                .body(new ParameterizedTypeReference<List<ProfileCard>>() {});
        if (cards == null) throw new IllegalStateException("Profile directory response is missing");
        return cards;
    }
}
