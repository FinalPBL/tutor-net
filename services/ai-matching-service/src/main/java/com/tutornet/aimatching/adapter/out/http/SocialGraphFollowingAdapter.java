package com.tutornet.aimatching.adapter.out.http;

import com.tutornet.aimatching.application.port.out.FollowingLookup;
import com.tutornet.aimatching.infrastructure.MatchingProperties;
import java.net.URI;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public class SocialGraphFollowingAdapter implements FollowingLookup {
    private static final int PAGE_SIZE = 100;
    private static final int MAX_PAGES = 10;
    private static final int MAX_PAGE_BYTES = 16_384;
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .build();
    private final RestClient client;
    private final MatchingProperties properties;

    public SocialGraphFollowingAdapter(RestClient platformRestClient, MatchingProperties properties) {
        this.client = platformRestClient;
        this.properties = properties;
    }

    @Override
    public Optional<Set<UUID>> findFollowing(String bearerToken) {
        if (!properties.socialGraphTieBreakEnabled()
                || properties.socialGraphBaseUrl().isBlank()) {
            return Optional.empty();
        }
        try {
            URI base = URI.create(properties.socialGraphBaseUrl());
            if (!("http".equals(base.getScheme()) || "https".equals(base.getScheme()))
                    || base.getHost() == null
                    || base.getUserInfo() != null
                    || base.getQuery() != null
                    || base.getFragment() != null
                    || !base.getPath().isEmpty()) return Optional.empty();
            Set<UUID> following = new HashSet<>();
            for (int page = 0; page < MAX_PAGES; page++) {
                JsonNode result = client.get()
                        .uri(UriComponentsBuilder.fromUri(base)
                                .path("/api/v1/me/following")
                                .queryParam("page", page)
                                .queryParam("size", PAGE_SIZE)
                                .build()
                                .toUri())
                        .header(HttpHeaders.AUTHORIZATION, bearerToken)
                        .exchange((request, response) -> {
                            if (response.getStatusCode().value() != 200) return null;
                            byte[] bytes = response.getBody().readNBytes(MAX_PAGE_BYTES + 1);
                            if (bytes.length > MAX_PAGE_BYTES) return null;
                            return JSON.readTree(bytes);
                        });
                if (result == null
                        || !result.isObject()
                        || result.size() != 4
                        || !result.path("items").isArray()
                        || result.path("items").size() > PAGE_SIZE
                        || !result.path("page").isInt()
                        || result.path("page").intValue() != page
                        || !result.path("size").isInt()
                        || result.path("size").intValue() != PAGE_SIZE
                        || !result.path("hasNext").isBoolean()) return Optional.empty();
                for (JsonNode item : result.path("items")) {
                    if (!item.isTextual()) return Optional.empty();
                    UUID id = UUID.fromString(item.asText());
                    if (!id.toString().equals(item.asText()) || !following.add(id)) return Optional.empty();
                }
                if (!result.path("hasNext").booleanValue()) return Optional.of(Set.copyOf(following));
                if (result.path("items").size() != PAGE_SIZE) return Optional.empty();
            }
        } catch (Exception unavailable) {
            return Optional.empty();
        }
        return Optional.empty();
    }
}
