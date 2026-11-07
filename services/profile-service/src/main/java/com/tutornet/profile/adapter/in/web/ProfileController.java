package com.tutornet.profile.adapter.in.web;

import com.tutornet.profile.application.port.in.ProfileServicePort;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/api/v1/profiles/me")
public class ProfileController {
    private final ProfileServicePort service;
    private final AccessPolicy policy;

    public ProfileController(ProfileServicePort service, AccessPolicy policy) {
        this.service = service;
        this.policy = policy;
    }

    @GetMapping
    public Object mine(@AuthenticationPrincipal Jwt jwt) {
        var id = policy.user(jwt);
        return service.mine(id, policy.owner(id, null));
    }

    @PatchMapping(consumes = "application/merge-patch+json")
    public Object patch(@AuthenticationPrincipal Jwt jwt, @RequestBody JsonNode patch) {
        var id = policy.user(jwt);
        var access = policy.owner(id, null);
        return service.patch(id, CommandParser.profile(patch, access), access);
    }
}
