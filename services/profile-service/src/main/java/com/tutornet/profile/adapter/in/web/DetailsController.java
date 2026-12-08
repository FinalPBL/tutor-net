package com.tutornet.profile.adapter.in.web;

import com.tutornet.profile.application.port.in.DetailsServicePort;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/api/v1/profiles/me")
public class DetailsController {
    private final DetailsServicePort service;
    private final AccessPolicy policy;

    public DetailsController(DetailsServicePort service, AccessPolicy policy) {
        this.service = service;
        this.policy = policy;
    }

    private boolean education(HttpServletRequest r) {
        return r.getRequestURI().contains("/educations");
    }

    private UUID user(Jwt jwt, boolean education) {
        UUID id = policy.user(jwt);
        if (education) policy.owner(id, null);
        else policy.reader(id);
        return id;
    }

    @GetMapping({"/educations", "/tutor/experiences"})
    public Object list(
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest r,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        boolean e = education(r);
        return service.list(user(jwt, e), e, null, page, size);
    }

    @GetMapping({"/educations/{id}", "/tutor/experiences/{id}"})
    public Object get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, HttpServletRequest r) {
        boolean e = education(r);
        return service.list(user(jwt, e), e, id);
    }

    @PostMapping(
            value = {"/educations", "/tutor/experiences"},
            consumes = "application/json")
    public ResponseEntity<?> create(
            @AuthenticationPrincipal Jwt jwt, @RequestBody JsonNode body, HttpServletRequest r) {
        boolean e = education(r);
        return ResponseEntity.status(201).body(service.save(user(jwt, e), e, null, CommandParser.detail(body, e)));
    }

    @PatchMapping(
            value = {"/educations/{id}", "/tutor/experiences/{id}"},
            consumes = "application/merge-patch+json")
    public Object update(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody JsonNode body, HttpServletRequest r) {
        boolean e = education(r);
        return service.save(user(jwt, e), e, id, CommandParser.detail(body, e));
    }

    @DeleteMapping({"/educations/{id}", "/tutor/experiences/{id}"})
    public ResponseEntity<?> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, HttpServletRequest r) {
        boolean e = education(r);
        service.delete(user(jwt, e), e, id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/tutor/rates")
    public Object rates(@AuthenticationPrincipal Jwt jwt) {
        return service.rates(user(jwt, false));
    }

    @PutMapping(value = "/tutor/rates/{billingUnit}", consumes = "application/json")
    public Object rate(@AuthenticationPrincipal Jwt jwt, @PathVariable String billingUnit, @RequestBody JsonNode body) {
        return service.rate(user(jwt, false), billingUnit, CommandParser.amount(body));
    }

    @DeleteMapping("/tutor/rates/{billingUnit}")
    public ResponseEntity<?> deleteRate(@AuthenticationPrincipal Jwt jwt, @PathVariable String billingUnit) {
        service.deleteRate(user(jwt, false), billingUnit);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/tutor/teaching-areas")
    public Object areas(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.areas(user(jwt, false), page, size);
    }

    @PutMapping(value = "/tutor/teaching-areas", consumes = "application/json")
    public Object areas(@AuthenticationPrincipal Jwt jwt, @RequestBody JsonNode body) {
        return service.areas(user(jwt, false), CommandParser.areas(body));
    }
}
