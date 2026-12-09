package com.tutornet.profile.adapter.in.web;

import com.tutornet.profile.application.error.ApiException;
import com.tutornet.profile.application.port.in.CertificateServicePort;
import java.util.UUID;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.*;

@RestController
public class CertificateController {
    private final CertificateServicePort files;
    private final AccessPolicy policy;
    private final FileAccessPolicy access;
    private final ObjectMapper json;

    public CertificateController(
            CertificateServicePort files, AccessPolicy policy, FileAccessPolicy access, ObjectMapper json) {
        this.files = files;
        this.policy = policy;
        this.access = access;
        this.json = json;
    }

    private UUID owner(Jwt jwt) {
        UUID id = policy.user(jwt);
        policy.reader(id);
        return id;
    }

    @GetMapping("/api/v1/profiles/me/tutor/certificates")
    public Object list(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return files.certificates(owner(jwt), null, page, size);
    }

    @GetMapping("/api/v1/profiles/me/tutor/certificates/{id}")
    public Object get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return files.certificates(owner(jwt), id);
    }

    @PostMapping(value = "/api/v1/profiles/me/tutor/certificates", consumes = "multipart/form-data")
    public ResponseEntity<?> create(
            @AuthenticationPrincipal Jwt jwt,
            @RequestPart("metadata") String metadata,
            @RequestPart("file") MultipartFile file) {
        UUID user = owner(jwt);
        JsonNode body;
        try {
            body = json.readTree(metadata);
        } catch (Exception e) {
            throw new ApiException(400, "MALFORMED_REQUEST", "Invalid metadata JSON");
        }
        return ResponseEntity.status(201)
                .body(files.create(user, CommandParser.certificate(body), new WebUpload(file)));
    }

    @PatchMapping(value = "/api/v1/profiles/me/tutor/certificates/{id}", consumes = "application/merge-patch+json")
    public Object metadata(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestBody JsonNode body) {
        return files.metadata(owner(jwt), id, CommandParser.certificate(body));
    }

    @PutMapping(value = "/api/v1/profiles/me/tutor/certificates/{id}/file", consumes = "multipart/form-data")
    public Object replace(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @RequestPart("file") MultipartFile file) {
        return files.replace(owner(jwt), id, new WebUpload(file));
    }

    @DeleteMapping("/api/v1/profiles/me/tutor/certificates/{id}")
    public ResponseEntity<?> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        files.delete(owner(jwt), id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/v1/tutors/{userId}/certificates/{id}/file")
    public Object certificateUrl(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID userId, @PathVariable UUID id) {
        access.view(jwt, userId, true);
        return files.url(userId, id);
    }
}
