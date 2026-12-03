package com.tutornet.profile.adapter.in.web;

import com.tutornet.profile.application.error.ApiException;
import com.tutornet.profile.application.port.in.ProfileDirectoryPort;
import com.tutornet.profile.application.port.in.ProfileDirectoryPort.ProfileCard;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/profiles")
public class ProfileDirectoryController {
    private final ProfileDirectoryPort directory;
    private final AccessPolicy policy;

    public ProfileDirectoryController(ProfileDirectoryPort directory, AccessPolicy policy) {
        this.directory = directory;
        this.policy = policy;
    }

    @GetMapping("/{userId}/summary")
    public ProfileCard summary(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID userId) {
        return directory.visibleProfiles(policy.user(jwt), List.of(userId)).stream()
                .findFirst()
                .orElseThrow(ApiException::missing);
    }

    @PostMapping("/directory/lookup")
    public List<ProfileCard> lookup(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody Lookup request) {
        return directory.visibleProfiles(policy.user(jwt), request.userIds());
    }

    public record Lookup(
            @NotNull @Size(min = 1, max = ProfileDirectoryPort.MAX_LOOKUP)
            List<@NotNull UUID> userIds) {}
}
