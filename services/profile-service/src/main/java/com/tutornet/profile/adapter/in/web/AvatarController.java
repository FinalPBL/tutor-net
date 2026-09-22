package com.tutornet.profile.adapter.in.web;

import com.tutornet.profile.application.port.in.AvatarServicePort;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.*;

@RestController
public class AvatarController {
    private final AvatarServicePort files;
    private final AccessPolicy policy;
    private final FileAccessPolicy access;
    private final ObjectMapper json;

    public AvatarController(AvatarServicePort files, AccessPolicy policy, FileAccessPolicy access, ObjectMapper json) {
        this.files = files;
        this.policy = policy;
        this.access = access;
        this.json = json;
    }

    private UUID owner(Jwt jwt, boolean tutor) {
        UUID id = policy.user(jwt);
        policy.owner(id, tutor ? "TUTOR" : null);
        return id;
    }

    @PutMapping(value = "/api/v1/profiles/me/avatar", consumes = "multipart/form-data")
    public Object avatar(@AuthenticationPrincipal Jwt jwt, @RequestPart("file") MultipartFile file) {
        return files.avatar(owner(jwt, false), new WebUpload(file));
    }

    @DeleteMapping("/api/v1/profiles/me/avatar")
    public ResponseEntity<?> deleteAvatar(@AuthenticationPrincipal Jwt jwt) {
        files.deleteAvatar(owner(jwt, false));
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/v1/profiles/{userId}/avatar")
    public Object avatarUrl(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID userId) {
        access.view(jwt, userId, false);
        return files.url(userId, null);
    }
}
