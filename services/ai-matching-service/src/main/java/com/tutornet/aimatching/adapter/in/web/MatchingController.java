package com.tutornet.aimatching.adapter.in.web;

import com.tutornet.aimatching.application.MatchingService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.Map;
import java.util.UUID;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/v1/ai/matching")
public class MatchingController {
    private final MatchingService service;

    public MatchingController(MatchingService service) {
        this.service = service;
    }

    @PostMapping("/recommendations")
    public Map<String, Object> recommendations(
            @RequestParam UUID opportunityId, @RequestParam(defaultValue = "20") @Min(1) @Max(50) int limit) {
        return service.recommend(opportunityId, limit);
    }
}
