package com.tutornet.profile.adapter.in.web;

import com.tutornet.profile.application.error.ApiException;
import com.tutornet.profile.application.port.in.InternalProjectionPort;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
public class InternalProfileController {
    private final InternalProjectionPort profiles;
    private final String clientId;

    public InternalProfileController(
            InternalProjectionPort profiles, @Value("${profile.reader-client-id:search-local}") String clientId) {
        this.profiles = profiles;
        this.clientId = clientId;
    }

    @GetMapping("/internal/v1/profiles/{userId}")
    public Object projection(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID userId) {
        String scope = jwt.getClaimAsString("scope");
        if (!clientId.equals(jwt.getClaimAsString("client_id"))
                || scope == null
                || !Arrays.asList(scope.split(" ")).contains("profile.projection.read"))
            throw new ApiException(403, "FORBIDDEN", "Service credential with profile.projection.read required");
        return profiles.get(userId);
    }
}
