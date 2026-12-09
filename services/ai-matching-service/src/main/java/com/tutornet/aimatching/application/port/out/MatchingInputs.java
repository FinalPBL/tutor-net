package com.tutornet.aimatching.application.port.out;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

public interface MatchingInputs {
    JsonNode opportunity(UUID opportunityId);

    JsonNode tutors(JsonNode opportunity);

    Optional<Set<UUID>> followingForOwner(JsonNode opportunity);
}
