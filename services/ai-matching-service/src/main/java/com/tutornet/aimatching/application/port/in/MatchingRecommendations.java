package com.tutornet.aimatching.application.port.in;

import java.util.Map;
import java.util.UUID;

public interface MatchingRecommendations {
    Map<String, Object> recommend(UUID opportunityId, int limit);
}
