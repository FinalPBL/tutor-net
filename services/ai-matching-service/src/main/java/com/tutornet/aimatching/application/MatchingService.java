package com.tutornet.aimatching.application;

import com.tutornet.aimatching.application.port.in.MatchingRecommendations;
import com.tutornet.aimatching.application.port.out.MatchingInputs;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;

@Service
public class MatchingService implements MatchingRecommendations {
    private final MatchingInputs inputs;

    public MatchingService(MatchingInputs inputs) {
        this.inputs = inputs;
    }

    public Map<String, Object> recommend(UUID opportunityId, int limit) {
        JsonNode opportunity = inputs.opportunity(opportunityId);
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

        JsonNode page = inputs.tutors(opportunity);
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
        Optional<Set<UUID>> following = matches.isEmpty() ? Optional.empty() : inputs.followingForOwner(opportunity);
        Set<UUID> followingIds = following.orElseGet(Set::of);
        matches.sort(Comparator.<Map<String, Object>, Integer>comparing(item -> followed(item, followingIds) ? 0 : 1)
                .thenComparing(item -> (String) item.get("tutorId")));
        if (following.isPresent()) {
            for (Map<String, Object> item : matches) {
                item.put(
                        "rankKey",
                        List.of(
                                "subject-grade",
                                "delivery-mode",
                                "secondary-signal",
                                followed(item, followingIds) ? "priority-0" : "priority-1",
                                item.get("tutorId")));
            }
        }
        return response(matches.stream().limit(limit).toList(), unavailable, "marketplace,search");
    }

    private static boolean followed(Map<String, Object> item, Set<UUID> following) {
        return canonicalUuid((String) item.get("tutorId"))
                .map(following::contains)
                .orElse(false);
    }

    private static Optional<UUID> canonicalUuid(String value) {
        try {
            UUID id = UUID.fromString(value);
            return id.toString().equals(value) ? Optional.of(id) : Optional.empty();
        } catch (RuntimeException invalidId) {
            return Optional.empty();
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

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isValueNode() ? value.asText() : "";
    }
}
