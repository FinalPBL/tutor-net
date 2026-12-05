package com.tutornet.marketplace.application.usecase;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.marketplace.domain.TutoringOpportunity;
import com.tutornet.marketplace.platform.configuration.MatchingProperties;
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

@Service
public class MatchingService {
    private final RestClient client;
    private final MatchingProperties properties;
    private final OpportunityService opportunities;
    private final ObjectMapper objectMapper;

    public MatchingService(
            RestClient platformRestClient,
            MatchingProperties properties,
            OpportunityService opportunities,
            ObjectMapper objectMapper) {
        this.client = platformRestClient;
        this.properties = properties;
        this.opportunities = opportunities;
        this.objectMapper = objectMapper;
    }

    public Map<String, Object> recommend(UUID opportunityId, int limit) {
        String bearer = bearerToken();
        JsonNode opportunity = opportunityNode(opportunities.get(opportunityId));
        if (!"OPEN".equals(text(opportunity, "status"))) return response(List.of(), List.of(), "marketplace");

        List<String> unavailable = unavailableReasons(opportunity);
        if (opportunity.path("feeAmount").isNumber()) unavailable.add("FEE_CURRENCY_UNAVAILABLE");

        JsonNode page = searchTutors(opportunity, bearer);
        List<Map<String, Object>> matches = new ArrayList<>();
        for (JsonNode candidate : page.path("items")) {
            if (!eligible(candidate, opportunity)) continue;
            String tutorId = text(candidate, "id");
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("tutorId", tutorId);
            item.put("decision", "ELIGIBLE");
            item.put("reasons", reasons(candidate, opportunity));
            item.put("rankKey", List.of("subject-grade", "delivery-mode", tutorId));
            matches.add(item);
        }
        matches.sort(Comparator.comparing(item -> (String) item.get("tutorId")));
        return response(matches.stream().limit(limit).toList(), unavailable, "marketplace,search");
    }

    private JsonNode searchTutors(JsonNode opportunity, String bearer) {
        if (properties.searchBaseUrl().isBlank()) throw new MatchingDependencyUnavailableException("search");
        UriComponentsBuilder uri = UriComponentsBuilder.fromUriString(properties.searchBaseUrl() + "/api/v1/search/tutors")
                .queryParam("subjectId", text(opportunity, "subjectId"))
                .queryParam("gradeId", text(opportunity, "gradeId"))
                .queryParam("size", 100).queryParam("sort", "id");
        String mode = text(opportunity, "teachingMode");
        if (!mode.isBlank() && !"BOTH".equals(mode)) uri.queryParam("mode", mode);
        try {
            return client.get().uri(uri.build(true).toUri()).header(HttpHeaders.AUTHORIZATION, bearer)
                    .retrieve().body(JsonNode.class);
        } catch (RuntimeException ex) {
            throw new MatchingDependencyUnavailableException("search", ex);
        }
    }

    private static boolean eligible(JsonNode candidate, JsonNode opportunity) {
        String subjectId = text(opportunity, "subjectId");
        String gradeId = text(opportunity, "gradeId");
        if (subjectId.isBlank() || gradeId.isBlank() || text(candidate, "id").isBlank()) return false;
        for (JsonNode item : candidate.path("skills").path("capabilities")) {
            if (subjectId.equals(text(item, "subjectId")) && containsText(item.path("gradeIds"), gradeId)) {
                String mode = text(opportunity, "teachingMode");
                return "BOTH".equals(mode) || containsText(candidate.path("profile").path("modes"), mode);
            }
        }
        return false;
    }

    private JsonNode opportunityNode(TutoringOpportunity opportunity) {
        var node = objectMapper.createObjectNode();
        var details = opportunity.details();
        node.put("status", opportunity.status().name());
        node.put("subjectId", details.subjectId().toString());
        node.put("gradeId", details.gradeId().toString());
        node.put("teachingMode", details.teachingMode().name());
        if (details.feeAmount() != null) node.put("feeAmount", details.feeAmount());
        node.set("timePreferences", objectMapper.valueToTree(details.timePreferences()));
        return node;
    }

    private static boolean containsText(JsonNode values, String expected) {
        for (JsonNode value : values) if (expected.equals(value.asText())) return true;
        return false;
    }

    private static List<Map<String, String>> reasons(JsonNode candidate, JsonNode opportunity) {
        List<Map<String, String>> reasons = new ArrayList<>();
        reasons.add(Map.of("code", "PUBLIC_PROFILE", "evidence", "Search returned a visible tutor profile"));
        reasons.add(Map.of("code", "SUBJECT_GRADE", "evidence", "Search capability matches subjectId and gradeId"));
        if (!"BOTH".equals(text(opportunity, "teachingMode")))
            reasons.add(Map.of("code", "DELIVERY_MODE", "evidence", "Search profile mode matches the opportunity"));
        return reasons;
    }

    private static Map<String, Object> response(List<Map<String, Object>> items, List<String> unavailable, String sources) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("contractVersion", "ai-matching-v1");
        response.put("eligibilityPolicyVersion", "eligibility-v1");
        response.put("sourceRevisions", Map.of("observedSources", sources));
        response.put("items", items);
        response.put("unavailableReasons", unavailable);
        return response;
    }

    static List<String> unavailableReasons(JsonNode opportunity) {
        if (opportunity.path("timePreferences").isMissingNode()
                || opportunity.path("timePreferences").isEmpty()) {
            return List.of("AVAILABILITY_TIMEZONE_UNAVAILABLE");
        }
        return List.of("AVAILABILITY_EVALUATION_UNAVAILABLE");
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isValueNode() ? value.asText() : "";
    }

    private static String bearerToken() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwt))
            throw new MatchingDependencyUnavailableException("authenticated session");
        boolean learner = authentication.getAuthorities().stream().anyMatch(a ->
                "ROLE_LEARNER".equals(a.getAuthority()) || "LEARNER".equals(a.getAuthority()));
        if (!learner) throw new AccessDeniedException("LEARNER role is required for matching recommendations");
        return "Bearer " + jwt.getToken().getTokenValue();
    }
}
