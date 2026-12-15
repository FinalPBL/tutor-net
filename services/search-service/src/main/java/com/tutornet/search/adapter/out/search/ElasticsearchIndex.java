package com.tutornet.search.adapter.out.search;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tutornet.search.application.SearchFailure;
import com.tutornet.search.application.port.in.SearchOperations.Page;
import com.tutornet.search.application.port.in.SearchOperations.TutorSnapshot;
import com.tutornet.search.application.port.out.SearchIndex;
import com.tutornet.search.domain.*;
import com.tutornet.search.platform.httpclient.RemoteServiceException;
import java.net.URI;
import java.time.Clock;
import java.util.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

public class ElasticsearchIndex implements SearchIndex {
    private static final long SNAPSHOT_TTL_MS = 60_000;
    private static final java.util.regex.Pattern CANONICAL_ID =
            java.util.regex.Pattern.compile("[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}");
    private static final String UPDATE = """
        if (ctx._source[params.field] == null || ctx._source[params.field].revision < params.revision) {
          ctx._source[params.field] = params.data;
        } else { ctx.op = 'noop'; }
        """;
    /** Owner events: ties apply in arrival order; only a strictly newer stored fragment wins. */
    private static final String REPLACE_UNLESS_NEWER = """
        if (ctx._source[params.field] == null || ctx._source[params.field].revision <= params.revision) {
          ctx._source[params.field] = params.data;
        } else { ctx.op = 'noop'; }
        """;

    private final RestClient http;
    private final ObjectMapper json;
    private final String baseUrl;
    private final String apiKey;
    private final Clock clock;
    private final java.util.function.Supplier<UUID> ids;
    private final SnapshotCursor snapshotCursor;

    public ElasticsearchIndex(
            RestClient http,
            ObjectMapper json,
            String baseUrl,
            String apiKey,
            Clock clock,
            java.util.function.Supplier<UUID> ids) {
        this(http, json, baseUrl, apiKey, clock, ids, "");
    }

    public ElasticsearchIndex(
            RestClient http,
            ObjectMapper json,
            String baseUrl,
            String apiKey,
            Clock clock,
            java.util.function.Supplier<UUID> ids,
            String snapshotCursorKey) {
        this.http = http;
        this.json = json;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.apiKey = apiKey;
        this.clock = clock;
        this.ids = ids;
        this.snapshotCursor = snapshotCursorKey.isBlank() ? null : new SnapshotCursor(json, snapshotCursorKey);
        URI uri = URI.create(this.baseUrl);
        if (!Set.of("http", "https").contains(uri.getScheme())
                || uri.getHost() == null
                || uri.getUserInfo() != null
                || uri.getQuery() != null
                || uri.getFragment() != null) throw new IllegalArgumentException("Invalid Elasticsearch URL");
    }

    @Override
    public Page search(IndexType type, SearchCriteria criteria) {
        JsonNode response = call(
                HttpMethod.POST,
                "/" + type.alias() + "/_search?allow_partial_search_results=false",
                ElasticsearchQueries.build(type, criteria, clock.instant()));
        if (response.path("timed_out").asBoolean()
                || response.path("_shards").path("failed").asInt() > 0
                || !response.path("hits").path("hits").isArray()) throw SearchFailure.unavailable("SEARCH_INCOMPLETE");
        var hits = response.path("hits").path("hits");
        var items = new ArrayList<Map<String, Object>>();
        for (var hit : hits) {
            if (items.size() == criteria.size()) break;
            items.add(json.convertValue(hit.path("_source"), new TypeReference<Map<String, Object>>() {}));
        }
        return new Page(List.copyOf(items), criteria.page(), criteria.size(), hits.size() > criteria.size());
    }

    @Override
    public TutorSnapshot tutorSnapshot(SearchCriteria criteria, UUID actor, String cursor) {
        if (snapshotCursor == null) throw SearchFailure.unavailable("SEARCH_SNAPSHOT_DISABLED");
        SnapshotCursor.State position = cursor == null ? null : snapshotCursor.decode(cursor, actor, criteria);
        long expiresAt = position == null ? clock.millis() + SNAPSHOT_TTL_MS : position.expiresAt();
        if (expiresAt <= clock.millis()) throw expiredSnapshot();

        String pit;
        if (position == null) {
            JsonNode opened = call(
                    HttpMethod.POST,
                    "/" + IndexType.TUTORS.alias() + "/_pit?keep_alive=60s&allow_partial_search_results=false",
                    null);
            pit = requireSnapshotId(opened.path("id"));
            if (!noFailedShards(opened)) {
                closeSnapshot(pit);
                throw SearchFailure.unavailable("SEARCH_INCOMPLETE");
            }
        } else {
            pit = position.pit();
        }
        String latestPit = pit;
        boolean retain = position != null;
        try {
            long remaining = expiresAt - clock.millis();
            if (remaining <= 0) throw expiredSnapshot();
            var query = new HashMap<>(ElasticsearchQueries.build(IndexType.TUTORS, criteria, clock.instant()));
            query.remove("from");
            query.put("size", criteria.size() + 1);
            query.put("track_total_hits", true);
            query.put("sort", List.of(Map.of("id", "asc"), Map.of("_shard_doc", "asc")));
            query.put("pit", Map.of("id", pit, "keep_alive", remaining + "ms"));
            if (position != null) query.put("search_after", List.of(position.lastId(), position.lastShard()));

            JsonNode response = call(HttpMethod.POST, "/_search?allow_partial_search_results=false", query);
            latestPit = requireSnapshotId(response.path("pit_id"));
            if (expiresAt <= clock.millis()) throw expiredSnapshot();
            TutorSnapshot result = snapshotPage(response, position, latestPit, expiresAt, actor, criteria);
            retain = retain || result.nextCursor() != null;
            return result;
        } catch (SearchFailure failure) {
            if (position != null && "ELASTICSEARCH_NOT_FOUND".equals(failure.code())) throw expiredSnapshot();
            throw failure;
        } finally {
            if (!retain) closeSnapshot(latestPit);
        }
    }

    private TutorSnapshot snapshotPage(
            JsonNode response,
            SnapshotCursor.State position,
            String pit,
            long expiresAt,
            UUID actor,
            SearchCriteria criteria) {
        var hitEnvelope = response.path("hits");
        var totalCount = hitEnvelope.path("total");
        var count = totalCount.path("value");
        var hits = hitEnvelope.path("hits");
        if (!response.path("timed_out").isBoolean()
                || response.path("timed_out").booleanValue()
                || !noFailedShards(response)
                || !hits.isArray()
                || !"eq".equals(totalCount.path("relation").asText())
                || !count.isIntegralNumber()
                || !count.canConvertToLong()) {
            throw SearchFailure.unavailable("SEARCH_INCOMPLETE");
        }
        long total = count.longValue();
        long seen = position == null ? 0 : position.seen();
        if (total < seen
                || (position != null && total != position.total())
                || hits.size() != Math.min(total - seen, criteria.size() + 1L)) {
            throw SearchFailure.unavailable("SEARCH_INCOMPLETE");
        }
        String previous = position == null ? null : position.lastId();
        var items = new ArrayList<Map<String, Object>>();
        SnapshotCursor.State next = null;
        for (var hit : hits) {
            var source = hit.path("_source");
            var sort = hit.path("sort");
            String id = source.path("id").asText("");
            if (!source.path("id").isTextual()
                    || !sort.isArray()
                    || sort.size() != 2
                    || !sort.get(0).isTextual()
                    || !id.equals(sort.get(0).textValue())
                    || !sort.get(1).isIntegralNumber()
                    || !sort.get(1).canConvertToLong()
                    || !CANONICAL_ID.matcher(id).matches()
                    || (previous != null && previous.compareTo(id) >= 0)) {
                throw SearchFailure.unavailable("SEARCH_INCOMPLETE");
            }
            previous = id;
            if (items.size() < criteria.size()) {
                items.add(json.convertValue(source, new TypeReference<Map<String, Object>>() {}));
                if (items.size() == criteria.size() && hits.size() > criteria.size()) {
                    next = new SnapshotCursor.State(
                            pit, id, sort.get(1).longValue(), seen + items.size(), total, expiresAt);
                }
            }
        }
        return new TutorSnapshot(
                List.copyOf(items), total, next == null ? null : snapshotCursor.encode(next, actor, criteria));
    }

    private static boolean noFailedShards(JsonNode response) {
        var failed = response.path("_shards").path("failed");
        return failed.isIntegralNumber() && failed.longValue() == 0;
    }

    private static String requireSnapshotId(JsonNode id) {
        if (!id.isTextual() || id.textValue().isBlank()) throw SearchFailure.unavailable("SEARCH_INCOMPLETE");
        return id.textValue();
    }

    private static SearchFailure expiredSnapshot() {
        return new SearchFailure(
                410, "SEARCH_SNAPSHOT_EXPIRED", "Search snapshot expired; restart from the first page");
    }

    private void closeSnapshot(String pit) {
        try {
            call(HttpMethod.DELETE, "/_pit", Map.of("id", pit));
        } catch (SearchFailure unavailable) {
            // The original PIT TTL bounds cleanup when Elasticsearch cannot close it now.
        }
    }

    @Override
    public void create(IndexType type, String index) {
        checkName(index);
        try (var stream = new ClassPathResource("search/" + type.prefix() + "-v1.json").getInputStream()) {
            call(HttpMethod.PUT, "/" + index, json.readTree(stream));
        } catch (SearchFailure e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Cannot load Search index mapping", e);
        }
    }

    @Override
    public String current(IndexType type) {
        JsonNode result = call(HttpMethod.GET, "/_alias/" + type.alias(), null);
        if (!result.isObject() || result.size() != 1) throw SearchFailure.unavailable("SEARCH_ALIAS_INVALID");
        return result.fieldNames().next();
    }

    @Override
    public void switchAlias(IndexType type, String expectedSource, String target) {
        checkName(target);
        if (!Objects.equals(expectedSource, current(type))) throw SearchFailure.unavailable("ALIAS_CHANGED");
        JsonNode response = call(
                HttpMethod.POST,
                "/_aliases",
                Map.of(
                        "actions",
                        List.of(
                                Map.of(
                                        "remove",
                                        Map.of("index", expectedSource, "alias", type.alias(), "must_exist", true)),
                                Map.of(
                                        "add",
                                        Map.of("index", target, "alias", type.alias(), "is_write_index", true)))));
        if (!response.path("acknowledged").asBoolean()
                || response.path("errors").asBoolean()
                || !target.equals(current(type))) throw SearchFailure.unavailable("ALIAS_SWITCH_UNCONFIRMED");
    }

    @Override
    public void apply(String target, ProjectionChange change) {
        checkName(target);
        ObjectNode data = json.valueToTree(change.snapshot());
        data.put("revision", change.revision());
        call(
                HttpMethod.POST,
                "/" + target + "/_update/" + change.id() + "?retry_on_conflict=5",
                Map.of(
                        "scripted_upsert",
                        true,
                        "upsert",
                        Map.of("id", change.id().toString()),
                        "script",
                        Map.of(
                                "lang",
                                "painless",
                                "source",
                                UPDATE,
                                "params",
                                Map.of(
                                        "field",
                                        change.source().field(),
                                        "revision",
                                        change.revision(),
                                        "data",
                                        data))));
    }

    @Override
    public void replaceLegacyProfile(String target, UUID id, ProjectionData.Profile profile) {
        checkName(target);
        replaceLegacy(target, id, ProjectionSource.PROFILE, profile);
    }

    @Override
    public void replaceLegacySkills(String target, UUID id, ProjectionData.Skills skills) {
        replaceLegacy(target, id, ProjectionSource.SKILLS, skills);
    }

    @Override
    public void replaceLegacy(String target, UUID id, ProjectionSource source, ProjectionData snapshot) {
        ObjectNode data = json.valueToTree(snapshot);
        data.put("revision", 1);
        upsert(target, id, "ctx._source[params.field] = params.data;", Map.of("field", source.field(), "data", data));
    }

    @Override
    public void replaceOrdered(
            String target, UUID id, ProjectionSource source, long revision, ProjectionData snapshot) {
        ObjectNode data = json.valueToTree(snapshot);
        data.put("revision", revision);
        upsert(target, id, REPLACE_UNLESS_NEWER, Map.of("field", source.field(), "revision", revision, "data", data));
    }

    private void upsert(String target, UUID id, String script, Map<String, Object> params) {
        checkName(target);
        call(
                HttpMethod.POST,
                "/" + target + "/_update/" + id + "?retry_on_conflict=5",
                Map.of(
                        "scripted_upsert",
                        true,
                        "upsert",
                        Map.of("id", id.toString()),
                        "script",
                        Map.of("lang", "painless", "source", script, "params", params)));
    }

    @Override
    public long refreshAndCount(String index) {
        checkName(index);
        var refresh = call(HttpMethod.POST, "/" + index + "/_refresh", null);
        if (refresh.path("_shards").path("failed").asInt() > 0) throw SearchFailure.unavailable("INDEX_REFRESH_FAILED");
        var count = call(HttpMethod.GET, "/" + index + "/_count", null);
        if (!count.path("count").canConvertToLong()
                || count.path("_shards").path("failed").asInt() > 0)
            throw SearchFailure.unavailable("INDEX_COUNT_FAILED");
        return count.path("count").asLong();
    }

    @Override
    public void initialize(IndexType type) {
        String existing = null;
        try {
            existing = current(type);
        } catch (SearchFailure e) {
            if (!e.code().equals("ELASTICSEARCH_NOT_FOUND")) throw e;
        }
        if (existing != null) {
            if (type == IndexType.TUTORS) updateTutorSkillIdsMapping(existing);
            return;
        }
        // Never resurrect a retained historical generation when recovering a missing alias.
        String target = type.prefix() + "-v1-bootstrap-" + ids.get();
        create(type, target);
        var result = call(
                HttpMethod.POST,
                "/_aliases",
                Map.of(
                        "actions",
                        List.of(Map.of(
                                "add", Map.of("index", target, "alias", type.alias(), "is_write_index", true)))));
        if (!result.path("acknowledged").asBoolean() || !target.equals(current(type)))
            throw SearchFailure.unavailable("SEARCH_INITIALIZATION_FAILED");
    }

    private void updateTutorSkillIdsMapping(String existing) {
        if (existing == null || !existing.matches("tutors-v1-[a-z0-9-]{1,100}")) {
            throw SearchFailure.unavailable("SEARCH_MAPPING_UNSUPPORTED_GENERATION");
        }
        JsonNode response;
        try {
            response = call(HttpMethod.GET, "/" + existing + "/_mapping", null);
        } catch (SearchFailure e) {
            // Alias discovery succeeded, so a missing concrete target is a schema/readiness
            // failure. It must never be mistaken for a missing alias and bootstrapped over.
            if (e.code().equals("ELASTICSEARCH_NOT_FOUND")) {
                throw SearchFailure.unavailable("SEARCH_MAPPING_INCOMPATIBLE");
            }
            throw e;
        }
        if (!response.isObject() || response.size() != 1 || !response.has(existing)) {
            throw SearchFailure.unavailable("SEARCH_MAPPING_INCOMPATIBLE");
        }
        JsonNode mapping = response.path(existing).path("mappings");
        if (!isSupportedTutorV1Mapping(mapping)) {
            throw SearchFailure.unavailable("SEARCH_MAPPING_INCOMPATIBLE");
        }
        JsonNode skillIds =
                mapping.path("properties").path("skills").path("properties").path("skillIds");
        if (!skillIds.isMissingNode()) {
            if (isCompatibleKeywordField(skillIds)) return;
            throw SearchFailure.unavailable("SEARCH_MAPPING_CONFLICT");
        }
        JsonNode updated = call(
                HttpMethod.PUT,
                "/" + existing + "/_mapping",
                Map.of(
                        "properties",
                        Map.of("skills", Map.of("properties", Map.of("skillIds", Map.of("type", "keyword"))))));
        JsonNode acknowledged = updated.path("acknowledged");
        if (!acknowledged.isBoolean() || !acknowledged.booleanValue()) {
            throw SearchFailure.unavailable("SEARCH_MAPPING_UPDATE_FAILED");
        }
    }

    private boolean isSupportedTutorV1Mapping(JsonNode mapping) {
        JsonNode properties = mapping.path("properties");
        JsonNode profile = properties.path("profile");
        JsonNode profileProperties = profile.path("properties");
        JsonNode skills = properties.path("skills");
        JsonNode skillProperties = skills.path("properties");
        JsonNode capabilities = skillProperties.path("capabilities");
        JsonNode capabilityProperties = capabilities.path("properties");
        return "strict".equals(mapping.path("dynamic").asText())
                && mapping.path("_meta").path("searchSchemaVersion").isIntegralNumber()
                && mapping.path("_meta").path("searchSchemaVersion").asInt() == 1
                && "keyword".equals(properties.path("id").path("type").asText())
                && isSupportedObjectMapping(profile)
                && "boolean"
                        .equals(profileProperties.path("visible").path("type").asText())
                && "text".equals(profileProperties.path("fullName").path("type").asText())
                && "text".equals(profileProperties.path("bio").path("type").asText())
                && isSupportedObjectMapping(skills)
                && "long".equals(skillProperties.path("revision").path("type").asText())
                && "nested".equals(capabilities.path("type").asText())
                && "keyword"
                        .equals(capabilityProperties
                                .path("subjectId")
                                .path("type")
                                .asText())
                && "keyword"
                        .equals(capabilityProperties
                                .path("gradeIds")
                                .path("type")
                                .asText())
                && "keyword"
                        .equals(capabilityProperties
                                .path("skillIds")
                                .path("type")
                                .asText());
    }

    private boolean isSupportedObjectMapping(JsonNode field) {
        boolean objectType = !field.has("type")
                || field.path("type").isTextual()
                        && "object".equals(field.path("type").asText());
        boolean enabled = !field.has("enabled")
                || field.path("enabled").isBoolean() && field.path("enabled").booleanValue();
        return field.isObject()
                && objectType
                && enabled
                && field.path("properties").isObject();
    }

    private boolean isCompatibleKeywordField(JsonNode field) {
        boolean indexed = !field.has("index")
                || field.path("index").isBoolean() && field.path("index").booleanValue();
        return field.isObject() && "keyword".equals(field.path("type").asText()) && indexed && !field.has("properties");
    }

    public boolean healthy() {
        try {
            for (var type : IndexType.values()) {
                current(type);
                var health = call(HttpMethod.GET, "/_cluster/health/" + type.alias(), null);
                if (health.path("timed_out").asBoolean()
                        || health.path("status").asText().equals("red")
                        || health.path("active_primary_shards").asInt() < 1) return false;
            }
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private JsonNode call(HttpMethod method, String path, Object body) {
        try {
            var request = http.method(method).uri(URI.create(baseUrl + path)).accept(MediaType.APPLICATION_JSON);
            if (apiKey != null && !apiKey.isBlank()) request.header("Authorization", "ApiKey " + apiKey);
            if (body != null) request.contentType(MediaType.APPLICATION_JSON).body(json.writeValueAsString(body));
            String value = request.retrieve().body(String.class);
            if (value == null) throw SearchFailure.unavailable("ELASTICSEARCH_INVALID_RESPONSE");
            return json.readTree(value);
        } catch (RemoteServiceException e) {
            throw SearchFailure.unavailable(
                    e.status().value() == 404 ? "ELASTICSEARCH_NOT_FOUND" : "ELASTICSEARCH_UNAVAILABLE");
        } catch (RestClientException e) {
            throw SearchFailure.unavailable("ELASTICSEARCH_UNAVAILABLE");
        } catch (java.io.IOException e) {
            throw SearchFailure.unavailable("ELASTICSEARCH_INVALID_RESPONSE");
        }
    }

    private void checkName(String name) {
        if (name == null || !name.matches("(?:tutors|opportunities)-(?:read|v1-[a-z0-9-]{1,100})"))
            throw new IllegalArgumentException("Invalid Search index name");
    }
}
