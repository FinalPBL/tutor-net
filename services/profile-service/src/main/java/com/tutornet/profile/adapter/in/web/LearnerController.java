package com.tutornet.profile.adapter.in.web;

import com.tutornet.profile.application.port.in.ProfileServicePort;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
public class LearnerController {
    private final ProfileServicePort service;
    private final AccessPolicy policy;

    public LearnerController(ProfileServicePort service, AccessPolicy policy) {
        this.service = service;
        this.policy = policy;
    }

    @GetMapping("/api/v1/learners/{userId}")
    public Object get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID userId) {
        policy.reader(policy.user(jwt));
        policy.visibleOwner(userId, "LEARNER");
        return service.publicLearner(userId);
    }
}
