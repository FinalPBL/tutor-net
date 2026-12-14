package com.tutornet.aimatching.adapter.out.http;

import com.tutornet.aimatching.application.MatchingDependencyUnavailableException;
import com.tutornet.aimatching.application.port.out.FollowingLookup;
import com.tutornet.aimatching.application.port.out.MatchingInputs;
import com.tutornet.aimatching.infrastructure.MatchingProperties;
import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public class HttpMatchingInputs implements MatchingInputs {
    private static final String E5_REVISION = "fd1525a9fd15316a2d503bf26ab031a61d056e98";
    private static final int MAX_MODEL_RESPONSE_BYTES = 1_024;
    private static final int MAX_OPPORTUNITY_RESPONSE_BYTES = 262_144;
    private static final int SEARCH_PAGE_SIZE = 100;
    private static final int MAX_SEARCH_RESPONSE_BYTES = 4 * 1024 * 1024;
    private static final JsonMapper STRICT_JSON = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();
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
            JsonNode opportunity = client.get()
                    .uri(properties.marketplaceBaseUrl() + "/api/v1/opportunities/{id}", opportunityId)
                    .header(HttpHeaders.AUTHORIZATION, bearer)
                    .exchange((request, response) -> boundedJson(response, MAX_OPPORTUNITY_RESPONSE_BYTES));
            if (opportunity == null || !opportunity.isObject()
                    || !opportunityId.toString().equals(text(opportunity, "id"))
                    || !Set.of("OPEN", "CLOSED", "CANCELLED").contains(text(opportunity, "status"))) {
                throw new IllegalStateException("Marketplace did not return the requested opportunity");
            }
            return opportunity;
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
                .queryParam("size", SEARCH_PAGE_SIZE)
                .queryParam("sort", "id");
        String mode = text(opportunity, "teachingMode");
        if (!mode.isBlank() && !"BOTH".equals(mode)) uri.queryParam("mode", mode);
        JsonNode page;
        try {
            page = client.get()
                    .uri(uri.build().encode().toUri())
                    .header(HttpHeaders.AUTHORIZATION, bearer)
                    .exchange((request, response) -> {
                        if (response.getStatusCode().value() != 200) {
                            throw new IllegalStateException("Search did not return a page");
                        }
                        return boundedJson(response, MAX_SEARCH_RESPONSE_BYTES);
                    });
        } catch (RuntimeException failure) {
            throw new MatchingDependencyUnavailableException("search", failure);
        }
        requireCompleteSearchPage(page);
        return page;
    }

    private static void requireCompleteSearchPage(JsonNode page) {
        if (page == null || !page.isObject() || !page.path("items").isArray()
                || !page.path("page").isInt() || page.path("page").intValue() != 0
                || !page.path("size").isInt() || page.path("size").intValue() != SEARCH_PAGE_SIZE
                || page.path("items").size() > SEARCH_PAGE_SIZE
                || !page.path("hasNext").isBoolean() || page.path("hasNext").booleanValue()) {
            throw incompleteSearchPage();
        }
        Set<String> seen = new HashSet<>();
        for (JsonNode candidate : page.path("items")) {
            JsonNode id = candidate.path("id");
            if (!id.isTextual() || canonicalUuid(id.asText()).isEmpty() || !seen.add(id.asText())) {
                throw incompleteSearchPage();
            }
        }
    }

    private static MatchingDependencyUnavailableException incompleteSearchPage() {
        return new MatchingDependencyUnavailableException("complete search candidate page", null);
    }

    private static JsonNode boundedJson(ClientHttpResponse response, int limit) throws IOException {
        if (response.getStatusCode().value() != 200) return null;
        byte[] body = response.getBody().readNBytes(limit + 1);
        return body.length > limit ? null : STRICT_JSON.readTree(body);
    }

    @Override
    public Optional<Set<UUID>> followingForOwner(JsonNode opportunity) {
        if (!properties.socialGraphTieBreakEnabled()
                || properties.socialGraphBaseUrl().isBlank()) {
            return Optional.empty();
        }
        if (!isOpportunityOwner(opportunity)) return Optional.empty();
        try {
            return followingLookup.findFollowing(bearerToken());
        } catch (RuntimeException unavailable) {
            return Optional.empty();
        }
    }

    @Override
    public boolean modelRankingEnabledForOwner(JsonNode opportunity) {
        return properties.localE5Port() != 0 && isOpportunityOwner(opportunity);
    }

    @Override
    public Optional<ModelOrder> modelOrderForOwner(JsonNode opportunity, Map<String, String> eligibleBios) {
        if (!modelRankingEnabledForOwner(opportunity) || eligibleBios.size() < 2
                || eligibleBios.size() > SEARCH_PAGE_SIZE) {
            return Optional.empty();
        }
        String title = opportunity.path("title").asText("").strip();
        if (title.isBlank() || title.codePointCount(0, title.length()) > 255) return Optional.empty();
        List<String> ids = eligibleBios.keySet().stream().sorted().toList();
        List<String> passages = ids.stream().map(eligibleBios::get).toList();
        if (passages.stream().anyMatch(bio -> bio.isBlank() || bio.codePointCount(0, bio.length()) > 2000)) {
            return Optional.empty();
        }
        try {
            JsonNode result = client.post()
                    .uri("http://127.0.0.1:" + properties.localE5Port() + "/rank")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of(
                            "query", title, "passages", passages,
                            "subject", text(opportunity, "subjectId"), "grade", text(opportunity, "gradeId"),
                            "deliveryMode", text(opportunity, "teachingMode")))
                    .exchange((request, response) -> {
                        if (response.getStatusCode().value() != 200) return null;
                        byte[] body = response.getBody().readNBytes(MAX_MODEL_RESPONSE_BYTES + 1);
                        return body.length > MAX_MODEL_RESPONSE_BYTES ? null : STRICT_JSON.readTree(body);
                    });
            if (result == null || !result.isObject() || result.size() != 2
                    || !E5_REVISION.equals(text(result, "revision"))) return Optional.empty();
            JsonNode groups = result.path("groups");
            if (!groups.isArray() || groups.isEmpty() || groups.size() > ids.size()) return Optional.empty();
            Map<String, Integer> positions = new HashMap<>();
            for (int position = 0; position < groups.size(); position++) {
                JsonNode group = groups.get(position);
                if (!group.isArray() || group.isEmpty() || group.size() > ids.size() - positions.size()) {
                    return Optional.empty();
                }
                for (JsonNode ordinal : group) {
                    if (!ordinal.isInt() || ordinal.asInt() < 0 || ordinal.asInt() >= ids.size()
                            || positions.putIfAbsent(ids.get(ordinal.asInt()), position) != null) return Optional.empty();
                }
            }
            if (positions.size() != ids.size()) return Optional.empty();
            return Optional.of(new ModelOrder(Map.copyOf(positions), E5_REVISION));
        } catch (RuntimeException unavailable) {
            return Optional.empty();
        }
    }

    private static boolean isOpportunityOwner(JsonNode opportunity) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwt) || !jwt.isAuthenticated()) {
            return false;
        }
        Optional<UUID> actor = canonicalUuid(jwt.getToken().getSubject());
        JsonNode owner = opportunity.path("learnerUserId");
        return isLearner(authentication)
                && "OPEN".equals(text(opportunity, "status"))
                && owner.isTextual()
                && actor.isPresent()
                && actor.equals(canonicalUuid(owner.asText()));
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
            if (!isLearner(authentication)) {
                throw new AccessDeniedException("LEARNER role is required for matching recommendations");
            }
            return "Bearer " + jwt.getToken().getTokenValue();
        }
        throw new MatchingDependencyUnavailableException("authenticated session");
    }

    private static boolean isLearner(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_LEARNER".equals(authority.getAuthority())
                        || "LEARNER".equals(authority.getAuthority()));
    }

    private static void requireConfigured(String value, String dependency) {
        if (value == null || value.isBlank()) throw new MatchingDependencyUnavailableException(dependency);
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isValueNode() ? value.asText() : "";
    }
}
