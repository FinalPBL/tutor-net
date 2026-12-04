package com.tutornet.search.adapter.out.http;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.search.adapter.projection.ProjectionCodec;
import com.tutornet.search.application.SearchFailure;
import com.tutornet.search.application.port.out.ProjectionSnapshots;
import com.tutornet.search.domain.*;
import java.net.URI;
import java.util.*;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

public class HttpProjectionSnapshots implements ProjectionSnapshots {
    public record Endpoint(String url, String token) {}

    private final RestClient http;
    private final ObjectMapper json;
    private final ProjectionCodec codec;
    private final Map<ProjectionSource, Endpoint> sources;
    private final Endpoint profile;
    private final Endpoint skill;

    public HttpProjectionSnapshots(
            RestClient http,
            ObjectMapper json,
            ProjectionCodec codec,
            Map<ProjectionSource, Endpoint> sources,
            Endpoint profile,
            Endpoint skill) {
        this.http = http;
        this.json = json;
        this.codec = codec;
        this.sources = Map.copyOf(sources);
        this.profile = profile;
        this.skill = skill;
        if (skill != null) validateEndpoint(skill);
        sources.values().forEach(HttpProjectionSnapshots::validateEndpoint);
        if (profile != null) validateEndpoint(profile);
    }

    private static void validateEndpoint(Endpoint endpoint) {
        URI uri = URI.create(endpoint.url());
        if (uri.getHost() == null
                || !Set.of("http", "https").contains(uri.getScheme())
                || uri.getUserInfo() != null
                || uri.getQuery() != null
                || uri.getFragment() != null) throw new IllegalArgumentException("Invalid source URL");
        if (!uri.getScheme().equals("https")
                && !Set.of("localhost", "127.0.0.1", "[::1]").contains(uri.getHost()))
            throw new IllegalArgumentException("Source HTTP is allowed only on loopback; use HTTPS remotely");
    }

    @Override
    public void requireExport(IndexType type) {
        if (!sources.keySet().containsAll(ProjectionSource.forIndex(type)))
            throw SearchFailure.unavailable("SOURCE_EXPORT_NOT_CONFIGURED");
    }

    @Override
    public Page page(ProjectionSource source, String snapshotId, String cursor) {
        var endpoint = sources.get(source);
        if (endpoint == null) throw SearchFailure.unavailable("SOURCE_EXPORT_NOT_CONFIGURED");
        var uri = UriComponentsBuilder.fromUriString(endpoint.url())
                .path("/internal/v1/search-export")
                .queryParam("source", source.name());
        if (snapshotId != null) uri.queryParam("snapshotId", snapshotId);
        if (cursor != null) uri.queryParam("cursor", cursor);
        JsonNode response = get(endpoint, uri.build().encode().toUri());
        try {
            if (!response.path("snapshotId").isTextual()
                    || response.path("snapshotId").asText().isBlank()
                    || response.path("snapshotId").asText().length() > 256
                    || !response.path("items").isArray()
                    || response.path("items").size() > 500
                    || !response.has("nextCursor")
                    || (!response.path("nextCursor").isNull()
                            && !response.path("nextCursor").isTextual()))
                throw new IllegalArgumentException("Invalid export page");
            var items = new ArrayList<ProjectionChange>();
            for (var item : response.path("items")) items.add(codec.decode(source, item));
            String next = response.path("nextCursor").isNull()
                    ? null
                    : response.path("nextCursor").asText();
            if (next != null && (next.isBlank() || next.length() > 1024))
                throw new IllegalArgumentException("Invalid cursor");
            return new Page(response.path("snapshotId").asText(), List.copyOf(items), next);
        } catch (RuntimeException e) {
            throw SearchFailure.unavailable("SOURCE_EXPORT_INVALID");
        }
    }

    @Override
    public ProjectionData.Profile profile(UUID userId) {
        if (profile == null || profile.token() == null || profile.token().isBlank())
            throw SearchFailure.unavailable("PROFILE_CREDENTIAL_REQUIRED");
        var response = get(profile, URI.create(profile.url() + "/internal/v1/profiles/" + userId));
        try {
            if (!response.path("userId").asText().equals(userId.toString())
                    || !response.path("tutorPublic").isBoolean())
                throw new IllegalArgumentException("Invalid Profile response");
            if (!response.path("tutorPublic").asBoolean())
                return new ProjectionData.Profile(false, null, null, null, null, null);
            var publicTutor = response.path("tutor");
            var tutor = publicTutor.path("tutor");
            if (!publicTutor.path("userId").asText().equals(userId.toString()))
                throw new IllegalArgumentException("Tutor ID mismatch");
            var areas = new ArrayList<UUID>();
            if (!tutor.path("teachingAreas").isArray() || !tutor.path("rates").isArray())
                throw new IllegalArgumentException("Invalid lists");
            for (var area : tutor.path("teachingAreas"))
                areas.add(UUID.fromString(area.path("id").asText()));
            var rates = new ArrayList<ProjectionData.Rate>();
            for (var rate : tutor.path("rates")) {
                if (!rate.path("amount").isNumber()) throw new IllegalArgumentException("Invalid amount");
                rates.add(new ProjectionData.Rate(
                        rate.path("amount").decimalValue(),
                        tutor.path("currency").asText(),
                        rate.path("billingUnit").asText()));
            }
            String mode = tutor.path("teachingMode").asText();
            List<String> modes = mode.equals("BOTH") ? List.of("ONLINE", "OFFLINE") : List.of(mode);
            return new ProjectionData.Profile(
                    true,
                    publicTutor.path("fullName").asText(),
                    publicTutor.path("bio").isTextual()
                            ? publicTutor.path("bio").asText()
                            : null,
                    areas,
                    modes,
                    rates);
        } catch (RuntimeException e) {
            throw SearchFailure.unavailable("PROFILE_SNAPSHOT_INVALID");
        }
    }

    @Override
    public ProjectionData.Skills skills(UUID userId) {
        if (skill == null || skill.token() == null || skill.token().isBlank())
            throw SearchFailure.unavailable("SKILL_CREDENTIAL_REQUIRED");
        var response =
                get(skill, URI.create(skill.url().replaceAll("/+$", "") + "/api/v1/tutors/" + userId + "/capability"));
        try {
            if (!response.path("tutorUserId").asText().equals(userId.toString())
                    || !response.path("teachingPairs").isArray()
                    || !response.path("skillIds").isArray())
                throw new IllegalArgumentException("Invalid Skill capability response");
            var capabilities = new ArrayList<ProjectionData.Capability>();
            for (var pair : response.path("teachingPairs")) {
                capabilities.add(new ProjectionData.Capability(
                        UUID.fromString(pair.path("subjectId").asText()),
                        List.of(UUID.fromString(pair.path("gradeId").asText())),
                        List.of()));
            }
            // Owner skillIds are independent of teachingPairs, not per-subject skills.
            // Do not invent a relationship or use updatedAt as a monotonic revision.
            var skillIds = new ArrayList<UUID>();
            for (var skillId : response.path("skillIds")) skillIds.add(UUID.fromString(skillId.asText()));
            return new ProjectionData.Skills(capabilities, skillIds);
        } catch (RuntimeException e) {
            throw SearchFailure.unavailable("SKILL_SNAPSHOT_INVALID");
        }
    }

    private JsonNode get(Endpoint endpoint, URI uri) {
        try {
            var request = http.get().uri(uri);
            if (endpoint.token() != null && !endpoint.token().isBlank())
                request.header("Authorization", "Bearer " + endpoint.token());
            String body = request.retrieve().body(String.class);
            if (body == null || body.length() > 4_000_000) throw SearchFailure.unavailable("SOURCE_RESPONSE_INVALID");
            return json.readTree(body);
        } catch (Exception e) {
            throw SearchFailure.unavailable("SOURCE_UNAVAILABLE");
        }
    }
}
