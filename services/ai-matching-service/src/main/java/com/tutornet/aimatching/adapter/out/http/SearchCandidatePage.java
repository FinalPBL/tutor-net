package com.tutornet.aimatching.adapter.out.http;

import com.tutornet.aimatching.application.AssistantAccessDeniedException;
import com.tutornet.aimatching.application.AssistantAuthenticationRequiredException;
import com.tutornet.aimatching.application.MatchingDependencyUnavailableException;
import com.tutornet.aimatching.domain.MatchingEvaluator;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;

final class SearchCandidatePage {
    private static final int SIZE = 100;
    private static final int MAX_PAGES = 4;
    private static final int MAX_RESPONSE_BYTES = 4 * 1024 * 1024;
    private static final int MAX_CURSOR_LENGTH = 6_000;
    private static final long MAX_TRAVERSAL_NANOS = TimeUnit.SECONDS.toNanos(60);
    private static final JsonMapper JSON = JsonMapper.builder()
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    private final ArrayNode items = JSON.createArrayNode();
    private final Set<String> cursors = new HashSet<>();
    private int total = -1;
    private String previousId = "";
    private boolean complete;

    static URI firstPageUri(String searchBaseUrl, String subjectId, String gradeId, String mode) {
        URI origin = MatchingDependencyOrigin.parse(searchBaseUrl, "search");
        UriComponentsBuilder uri = UriComponentsBuilder.fromUri(origin)
                .path("/api/v1/search/tutors/snapshot")
                .queryParam("subjectId", subjectId)
                .queryParam("gradeId", gradeId)
                .queryParam("size", SIZE)
                .queryParam("sort", "id");
        if (!mode.isBlank() && !"BOTH".equals(mode)) {
            uri.queryParam("mode", mode);
        }
        return uri.build().encode().toUri();
    }

    static ArrayNode fetch(RestClient client, URI firstPage, String bearer) {
        SearchCandidatePage snapshot = new SearchCandidatePage();
        String cursor = null;
        int remainingBytes = MAX_RESPONSE_BYTES;
        long started = System.nanoTime();
        for (int request = 0; request < MAX_PAGES; request++) {
            if (remainingBytes == 0 || System.nanoTime() - started >= MAX_TRAVERSAL_NANOS) throw incomplete();
            URI uri = cursor == null
                    ? firstPage
                    : URI.create(
                            firstPage.toASCIIString() + "&cursor=" + URLEncoder.encode(cursor, StandardCharsets.UTF_8));
            int limit = remainingBytes;
            try {
                byte[] body = client.get()
                        .uri(uri)
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .exchange((outbound, response) -> {
                            int status = response.getStatusCode().value();
                            if (status == 401) {
                                throw new AssistantAuthenticationRequiredException("Search rejected authentication");
                            }
                            if (status == 403) {
                                throw new AssistantAccessDeniedException("Search denied access");
                            }
                            if (status == 410) throw incomplete();
                            if (status != 200) throw new MatchingDependencyUnavailableException("search", null);
                            return response.getBody().readNBytes(limit + 1);
                        });
                if (body == null || body.length > limit || System.nanoTime() - started >= MAX_TRAVERSAL_NANOS) {
                    throw incomplete();
                }
                remainingBytes -= body.length;
                cursor = snapshot.append(JSON.readTree(body));
                if (cursor == null) return snapshot.items();
            } catch (AssistantAuthenticationRequiredException
                    | AssistantAccessDeniedException
                    | MatchingDependencyUnavailableException expected) {
                throw expected;
            } catch (RuntimeException failure) {
                // A transport error can contain the request URI and its opaque cursor.
                throw new MatchingDependencyUnavailableException("search", null);
            }
        }
        throw incomplete();
    }

    String append(JsonNode page) {
        if (page == null
                || !page.isObject()
                || page.size() != 3
                || !page.path("items").isArray()
                || complete) {
            throw incomplete();
        }
        JsonNode count = page.path("total");
        if (!count.isIntegralNumber()
                || !count.canConvertToInt()
                || count.intValue() < 0
                || count.intValue() > MAX_PAGES * SIZE
                || (total >= 0 && count.intValue() != total)) {
            throw incomplete();
        }
        total = count.intValue();
        JsonNode next = page.path("nextCursor");
        JsonNode slice = page.path("items");
        int remaining = total - items.size();
        if (slice.size() != Math.min(SIZE, remaining) || next.isNull() != (slice.size() == remaining)) {
            throw incomplete();
        }
        String cursor = null;
        if (!next.isNull()) {
            if (!next.isTextual()
                    || next.asText().isBlank()
                    || next.asText().length() > MAX_CURSOR_LENGTH
                    || !cursors.add(next.asText())) {
                throw incomplete();
            }
            cursor = next.asText();
        }
        for (JsonNode candidate : slice) {
            JsonNode id = candidate.path("id");
            // Strict ascending canonical IDs enforce uniqueness within and across slices.
            if (!id.isTextual()
                    || MatchingEvaluator.canonicalUuid(id.asText()).isEmpty()
                    || previousId.compareTo(id.asText()) >= 0) {
                throw incomplete();
            }
            previousId = id.asText();
        }
        slice.forEach(items::add);
        complete = next.isNull();
        return cursor;
    }

    ArrayNode items() {
        if (!complete) throw incomplete();
        return items;
    }

    private static MatchingDependencyUnavailableException incomplete() {
        return new MatchingDependencyUnavailableException("complete search candidate page", null);
    }
}
