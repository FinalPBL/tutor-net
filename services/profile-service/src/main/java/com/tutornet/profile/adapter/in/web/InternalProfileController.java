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
    private final String feedClientId;

    public InternalProfileController(
            InternalProjectionPort profiles,
            @Value("${profile.reader-client-id:search-local}") String clientId,
            @Value("${profile.feed-reader-client-id:feed-service}") String feedClientId) {
        this.profiles = profiles;
        this.clientId = clientId;
        this.feedClientId = feedClientId;
    }

    @GetMapping("/internal/v1/profiles/{userId}")
    public Object projection(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID userId) {
        requireClient(jwt, clientId, "profile.projection.read");
        return profiles.get(userId);
    }

    @GetMapping("/internal/v1/profiles/{userId}/feed-author")
    public InternalProjectionPort.Author author(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID userId) {
        requireClient(jwt, feedClientId, "profile.feed-author.read");
        return profiles.author(userId);
    }

    private void requireClient(Jwt jwt, String requiredClient, String requiredScope) {
        String scope = jwt.getClaimAsString("scope");
        if (!requiredClient.equals(jwt.getClaimAsString("client_id"))
                || scope == null
                || !Arrays.asList(scope.split(" ")).contains(requiredScope))
            throw new ApiException(403, "FORBIDDEN", "Service credential with " + requiredScope + " required");
    }
}
