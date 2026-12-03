package com.tutornet.profile.adapter.in.web;

import com.tutornet.profile.application.port.in.ProfileServicePort;
import com.tutornet.profile.application.port.in.ProfileVerificationServicePort;
import java.util.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;

@RestController
public class AdminProfileController {
    private final ProfileVerificationServicePort service;
    private final ProfileServicePort profiles;
    private final AccessPolicy policy;

    public AdminProfileController(
            ProfileVerificationServicePort service, ProfileServicePort profiles, AccessPolicy policy) {
        this.service = service;
        this.profiles = profiles;
        this.policy = policy;
    }

    private UUID actor(Jwt jwt, String role) {
        UUID id = policy.user(jwt);
        policy.owner(id, role);
        return id;
    }

    @GetMapping("/api/v1/admin/profiles")
    public Object profiles(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String status) {
        actor(jwt, "ADMIN");
        return service.list(page, size, status);
    }

    @GetMapping("/api/v1/admin/profiles/{userId}")
    public Object profile(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID userId) {
        actor(jwt, "ADMIN");
        return profiles.adminDetail(userId);
    }

    @PostMapping(value = "/api/v1/admin/tutors/{userId}/verification", consumes = "application/json")
    public Object decide(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID userId, @RequestBody JsonNode j) {
        return service.decide(actor(jwt, "ADMIN"), userId, CommandParser.decision(j));
    }

    @PostMapping("/api/v1/profiles/me/tutor/verification-requests")
    public Object request(@AuthenticationPrincipal Jwt jwt) {
        UUID user = policy.user(jwt);
        policy.reader(user);
        return service.requestAgain(user);
    }
}
