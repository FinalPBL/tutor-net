package com.tutornet.search.adapter.out.search;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tutornet.search.domain.IndexType;
import com.tutornet.search.domain.ProjectionChange;
import com.tutornet.search.domain.ProjectionData;
import com.tutornet.search.domain.ProjectionSource;
import com.tutornet.search.support.SearchFixtures;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Real Elasticsearch compatibility regression for an existing strict tutors index. */
@Tag("es-upgrade")
@Testcontainers
class ElasticsearchIndexMappingUpgradeIT {
    @Container
    static final GenericContainer<?> ELASTIC = new GenericContainer<>(
                    "docker.elastic.co/elasticsearch/elasticsearch:9.1.5")
            .withEnv("discovery.type", "single-node")
            .withEnv("xpack.security.enabled", "false")
            .withEnv("ES_JAVA_OPTS", "-Xms512m -Xmx512m")
            .withExposedPorts(9200)
            .waitingFor(Wait.forHttp("/").forStatusCode(200));

    @Test
    void upgradesExistingStrictIndexWithoutReplacingAliasOrDocument() throws Exception {
        ObjectMapper json = new ObjectMapper();
        String baseUrl = "http://" + ELASTIC.getHost() + ":" + ELASTIC.getMappedPort(9200);
        RestClient client = RestClient.builder().build();
        String indexName = "tutors-v1-upgrade-regression";

        ObjectNode oldMapping;
        try (var stream = new ClassPathResource("search/tutors-v1.json").getInputStream()) {
            oldMapping = (ObjectNode) json.readTree(stream);
        }
        ((ObjectNode) oldMapping
                        .path("mappings")
                        .path("properties")
                        .path("skills")
                        .path("properties"))
                .remove("skillIds");
        put(client, baseUrl + "/" + indexName, oldMapping);
        put(
                client,
                baseUrl + "/" + indexName + "/_doc/" + SearchFixtures.TUTOR + "?refresh=true",
                Map.of(
                        "id", SearchFixtures.TUTOR.toString(),
                        "profile", Map.of("visible", true, "fullName", "Existing tutor"),
                        "skills",
                                Map.of(
                                        "revision",
                                        3,
                                        "capabilities",
                                        List.of(Map.of(
                                                "subjectId", SearchFixtures.MATH.toString(), "gradeIds", List.of())))));
        post(
                client,
                baseUrl + "/_aliases",
                Map.of(
                        "actions",
                        List.of(Map.of(
                                "add", Map.of("index", indexName, "alias", "tutors-read", "is_write_index", true)))));

        ElasticsearchIndex index =
                new ElasticsearchIndex(client, json, baseUrl, null, Clock.systemUTC(), UUID::randomUUID);
        index.initialize(IndexType.TUTORS);

        JsonNode mapping = get(json, client, baseUrl + "/" + indexName + "/_mapping");
        assertThat(mapping.path(indexName)
                        .path("mappings")
                        .path("properties")
                        .path("skills")
                        .path("properties")
                        .path("skillIds")
                        .path("type")
                        .asText())
                .isEqualTo("keyword");
        assertThat(index.current(IndexType.TUTORS)).isEqualTo(indexName);
        JsonNode before = get(json, client, baseUrl + "/" + indexName + "/_doc/" + SearchFixtures.TUTOR);
        assertThat(before.path("_source").path("profile").path("fullName").asText())
                .isEqualTo("Existing tutor");

        index.apply(
                indexName,
                new ProjectionChange(
                        SearchFixtures.TUTOR,
                        ProjectionSource.SKILLS,
                        4,
                        new ProjectionData.Skills(
                                List.of(new ProjectionData.Capability(SearchFixtures.MATH, List.of(), List.of())),
                                List.of(SearchFixtures.MATH))));
        index.apply(
                indexName,
                new ProjectionChange(
                        SearchFixtures.TUTOR,
                        ProjectionSource.SKILLS,
                        3,
                        new ProjectionData.Skills(
                                List.of(new ProjectionData.Capability(SearchFixtures.MATH, List.of(), List.of())),
                                List.of())));
        post(client, baseUrl + "/" + indexName + "/_refresh", Map.of());
        JsonNode after = get(json, client, baseUrl + "/" + indexName + "/_doc/" + SearchFixtures.TUTOR);
        assertThat(after.path("_source").path("profile").path("fullName").asText())
                .isEqualTo("Existing tutor");
        assertThat(after.path("_source").path("skills").path("skillIds").get(0).asText())
                .isEqualTo(SearchFixtures.MATH.toString());
        assertThat(after.path("_source").path("skills").path("revision").asLong())
                .isEqualTo(4);
    }

    private static void put(RestClient client, String url, Object body) {
        client.put()
                .uri(url)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .toBodilessEntity();
    }

    private static void post(RestClient client, String url, Object body) {
        client.post()
                .uri(url)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .toBodilessEntity();
    }

    private static JsonNode get(ObjectMapper json, RestClient client, String url) throws Exception {
        return json.readTree(client.get().uri(url).retrieve().body(String.class));
    }
}
