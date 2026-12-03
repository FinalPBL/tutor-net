package com.tutornet.aimatching.application;

import com.tutornet.aimatching.infrastructure.MatchingProperties;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.JsonNode;

@Service
public class MatchingService {
    private final RestClient client;
    private final MatchingProperties properties;

    public MatchingService(RestClient platformRestClient, MatchingProperties properties) {
        this.client = platformRestClient;
        this.properties = properties;
    }

    public Map<String, Object> recommend(UUID opportunityId, int limit) {
        String bearer = bearerToken();
        JsonNode opportunity = getMarketplaceOpportunity(opportunityId, bearer);
        String status = text(opportunity, "status");
        List<String> unavailable = new ArrayList<>();
        if (!"OPEN".equals(status)) {
            return response(List.of(), unavailable, "marketplace");
        }
        if (opportunity.path("timePreferences").isMissingNode()
                || opportunity.path("timePreferences").isEmpty()) {
            unavailable.add("AVAILABILITY_TIMEZONE_UNAVAILABLE");
        }
        if (opportunity.path("feeAmount").isNumber()) {
            unavailable.add("FEE_CURRENCY_UNAVAILABLE");
        }

        JsonNode page = searchTutors(opportunity, bearer);
        List<Map<String, Object>> matches = new ArrayList<>();
        for (JsonNode candidate : page.path("items")) {
            if (eligible(candidate, opportunity)) {
                String tutorId = text(candidate, "id");
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("tutorId", tutorId);
                item.put("decision", "ELIGIBLE");
                item.put("reasons", reasons(candidate, opportunity));
                item.put("rankKey", List.of("subject-grade", "delivery-mode", tutorId));
                matches.add(item);
            }
        }
        matches.sort(Comparator.comparing(item -> (String) item.get("tutorId")));
        return response(matches.stream().limit(limit).toList(), unavailable, "marketplace,search");
    }

    private JsonNode getMarketplaceOpportunity(UUID id, String bearer) {
        requireConfigured(properties.marketplaceBaseUrl(), "marketplace");
        try {
            return client.get()
                    .uri(properties.marketplaceBaseUrl() + "/api/v1/opportunities/{id}", id)
                    .header(HttpHeaders.AUTHORIZATION, bearer)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RuntimeException ex) {
            throw new MatchingDependencyUnavailableException("marketplace", ex);
        }
    }

    private JsonNode searchTutors(JsonNode opportunity, String bearer) {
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
        } catch (RuntimeException ex) {
            throw new MatchingDependencyUnavailableException("search", ex);
        }
    }

    private boolean eligible(JsonNode candidate, JsonNode opportunity) {
        String subjectId = text(opportunity, "subjectId");
        String gradeId = text(opportunity, "gradeId");
        if (subjectId.isBlank() || gradeId.isBlank() || text(candidate, "id").isBlank()) return false;
        boolean capability = false;
        for (JsonNode item : candidate.path("skills").path("capabilities")) {
            if (subjectId.equals(text(item, "subjectId")) && containsText(item.path("gradeIds"), gradeId)) {
                capability = true;
                break;
            }
        }
        if (!capability) return false;
        String mode = text(opportunity, "teachingMode");
        if (!"BOTH".equals(mode) && !containsText(candidate.path("profile").path("modes"), mode)) return false;
        return true;
    }

    private static boolean containsText(JsonNode values, String expected) {
        for (JsonNode value : values) {
            if (expected.equals(value.asText())) return true;
        }
        return false;
    }

    private List<Map<String, String>> reasons(JsonNode candidate, JsonNode opportunity) {
        List<Map<String, String>> reasons = new ArrayList<>();
        reasons.add(reason("PUBLIC_PROFILE", "Search returned a visible tutor profile"));
        reasons.add(reason("SUBJECT_GRADE", "Search capability matches subjectId and gradeId"));
        if (!"BOTH".equals(text(opportunity, "teachingMode"))) {
            reasons.add(reason("DELIVERY_MODE", "Search profile mode matches the opportunity"));
        }
        return reasons;
    }

    private static Map<String, String> reason(String code, String evidence) {
        return Map.of("code", code, "evidence", evidence);
    }

    private static Map<String, Object> response(
            List<Map<String, Object>> items, List<String> unavailable, String sources) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("contractVersion", "ai-matching-v1");
        response.put("eligibilityPolicyVersion", "eligibility-v1");
        response.put("sourceRevisions", Map.of("observedSources", sources));
        response.put("items", items);
        response.put("unavailableReasons", unavailable);
        return response;
    }

    private String bearerToken() {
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
