package com.tutornet.aimatching.adapter.in.web;

import com.tutornet.aimatching.application.port.in.MatchingRecommendations;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.Map;
import java.util.UUID;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/v1/ai/matching")
public class MatchingController {
    private final MatchingRecommendations service;

    public MatchingController(MatchingRecommendations service) {
        this.service = service;
    }

    @PostMapping("/recommendations")
    public Map<String, Object> recommendations(@Valid @RequestBody RecommendationRequest request) {
        return service.recommend(request.opportunityId(), request.limit());
    }

    public record RecommendationRequest(
            @NotNull UUID opportunityId, @Min(1) @Max(50) Integer limit) {
        public RecommendationRequest {
            if (limit == null) limit = 20;
        }
    }
}
