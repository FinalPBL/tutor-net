package com.tutornet.profile.adapter.in.web;

import com.tutornet.profile.application.port.in.CertificateVerificationServicePort;
import com.tutornet.profile.application.port.in.ProfileServicePort;
import java.util.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;

@RestController
public class AdminCertificateController {
    private final CertificateVerificationServicePort service;
    private final ProfileServicePort profiles;
    private final AccessPolicy policy;

    public AdminCertificateController(
            CertificateVerificationServicePort service, ProfileServicePort profiles, AccessPolicy policy) {
        this.service = service;
        this.profiles = profiles;
        this.policy = policy;
    }

    private UUID actor(Jwt jwt, String role) {
        UUID id = policy.user(jwt);
        policy.owner(id, role);
        return id;
    }

    @GetMapping("/api/v1/admin/certificates")
    public Object certificates(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String status) {
        actor(jwt, "ADMIN");
        return service.list(page, size, status);
    }

    @GetMapping("/api/v1/admin/certificates/{id}")
    public Object certificate(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        actor(jwt, "ADMIN");
        return service.certificate(id);
    }

    @PostMapping(value = "/api/v1/admin/certificates/{id}/verification", consumes = "application/json")
    public Object decideCertificate(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody JsonNode j) {
        UUID admin = actor(jwt, "ADMIN");
        @SuppressWarnings("unchecked")
        var c = (com.tutornet.profile.application.port.in.dto.Responses.AdminCertificate) service.certificate(id);
        return service.decide(admin, UUID.fromString(c.userId()), id, CommandParser.decision(j));
    }

    @PostMapping("/api/v1/profiles/me/tutor/certificates/{id}/verification-requests")
    public Object requestCertificate(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        UUID user = policy.user(jwt);
        policy.reader(user);
        return service.requestAgain(user, id);
    }
}
