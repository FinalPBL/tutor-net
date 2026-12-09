package com.tutornet.aimatching.adapter.out.http;

import com.tutornet.aimatching.application.MatchingDependencyUnavailableException;
import com.tutornet.aimatching.application.port.out.FollowingLookup;
import com.tutornet.aimatching.application.port.out.MatchingInputs;
import com.tutornet.aimatching.infrastructure.MatchingProperties;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;

@Component
public class HttpMatchingInputs implements MatchingInputs {
    private final RestClient client;
    private final MatchingProperties properties;
    private final FollowingLookup followingLookup;

    public HttpMatchingInputs(
            RestClient platformRestClient, MatchingProperties properties, FollowingLookup followingLookup) {
        this.client = platformRestClient;
        this.properties = properties;
        this.followingLookup = followingLookup;
    }

    @Override
    public JsonNode opportunity(UUID opportunityId) {
        String bearer = bearerToken();
        requireConfigured(properties.marketplaceBaseUrl(), "marketplace");
        try {
            return client.get()
                    .uri(properties.marketplaceBaseUrl() + "/api/v1/opportunities/{id}", opportunityId)
                    .header(HttpHeaders.AUTHORIZATION, bearer)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RuntimeException failure) {
            throw new MatchingDependencyUnavailableException("marketplace", failure);
        }
    }

    @Override
    public JsonNode tutors(JsonNode opportunity) {
        String bearer = bearerToken();
        requireConfigured(properties.searchBaseUrl(), "search");
        UriComponentsBuilder uri = UriComponentsBuilder.fromUriString(
                        properties.searchBaseUrl() + "/api/v1/search/tutors")
                .queryParam("subjectId", text(opportunity, "subjectId"))
                .queryParam("gradeId", text(opportunity, "gradeId"))
                .queryParam("size", 100)
                .queryParam("sort", "id");
        String mode = text(opportunity, "teachingMode");
        if (!mode.isBlank() && !"BOTH".equals(mode)) uri.queryParam("mode", mode);
        try {
            return client.get()
                    .uri(uri.build(true).toUri())
                    .header(HttpHeaders.AUTHORIZATION, bearer)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RuntimeException failure) {
            throw new MatchingDependencyUnavailableException("search", failure);
        }
    }

    @Override
    public Optional<Set<UUID>> followingForOwner(JsonNode opportunity) {
        if (!properties.socialGraphTieBreakEnabled()
                || properties.socialGraphBaseUrl().isBlank()) {
            return Optional.empty();
        }
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwt) || !jwt.isAuthenticated()) {
            return Optional.empty();
        }
        Optional<UUID> actor = canonicalUuid(jwt.getToken().getSubject());
        JsonNode owner = opportunity.path("learnerUserId");
        if (!"OPEN".equals(text(opportunity, "status"))
                || !owner.isTextual()
                || actor.isEmpty()
                || !actor.equals(canonicalUuid(owner.asText()))) return Optional.empty();
        try {
            return followingLookup.findFollowing(bearerToken());
        } catch (RuntimeException unavailable) {
            return Optional.empty();
        }
    }

    private static Optional<UUID> canonicalUuid(String value) {
        try {
            UUID id = UUID.fromString(value);
            return id.toString().equals(value) ? Optional.of(id) : Optional.empty();
        } catch (RuntimeException invalidId) {
            return Optional.empty();
        }
    }

    private static String bearerToken() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken jwt) {
            boolean learner = authentication.getAuthorities().stream()
                    .anyMatch(authority -> "ROLE_LEARNER".equals(authority.getAuthority())
                            || "LEARNER".equals(authority.getAuthority()));
            if (!learner) throw new AccessDeniedException("LEARNER role is required for matching recommendations");
            return "Bearer " + jwt.getToken().getTokenValue();
        }
        throw new MatchingDependencyUnavailableException("authenticated session");
    }

    private static void requireConfigured(String value, String dependency) {
        if (value == null || value.isBlank()) throw new MatchingDependencyUnavailableException(dependency);
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isValueNode() ? value.asText() : "";
    }
}
