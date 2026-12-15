package com.tutornet.aimatching.adapter.out.http;

import com.tutornet.aimatching.domain.MatchingEvaluator;
import java.util.HashSet;
import java.util.Set;
import tools.jackson.databind.JsonNode;

final class SearchCandidatePage {
    static final int SIZE = 100;
    static final int MAX_RESPONSE_BYTES = 4 * 1024 * 1024;

    private SearchCandidatePage() {}

    static boolean isValidFirstPage(JsonNode page) {
        if (page == null
                || !page.isObject()
                || !page.path("items").isArray()
                || !page.path("page").isInt()
                || page.path("page").intValue() != 0
                || !page.path("size").isInt()
                || page.path("size").intValue() != SIZE
                || page.path("items").size() > SIZE
                || !page.path("hasNext").isBoolean()) {
            return false;
        }
        Set<String> seen = new HashSet<>();
        for (JsonNode candidate : page.path("items")) {
            JsonNode id = candidate.path("id");
            if (!id.isTextual() || MatchingEvaluator.canonicalUuid(id.asText()).isEmpty() || !seen.add(id.asText())) {
                return false;
            }
        }
        return true;
    }
}
