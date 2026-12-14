package com.tutornet.aimatching.application.port.out;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

public interface MatchingInputs {
    JsonNode opportunity(UUID opportunityId);

    JsonNode tutors(JsonNode opportunity);

    Optional<Set<UUID>> followingForOwner(JsonNode opportunity);

    default boolean modelRankingEnabledForOwner(JsonNode opportunity) {
        return false;
    }

    default Optional<ModelOrder> modelOrderForOwner(JsonNode opportunity, Map<String, String> eligibleBios) {
        return Optional.empty();
    }

    record ModelOrder(Map<String, Integer> positions, String revision) {}
}
