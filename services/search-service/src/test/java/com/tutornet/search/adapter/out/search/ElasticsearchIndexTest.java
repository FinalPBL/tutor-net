package com.tutornet.search.adapter.out.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.tutornet.search.application.SearchFailure;
import com.tutornet.search.domain.IndexType;
import com.tutornet.search.platform.httpclient.RemoteServiceException;
import java.time.Clock;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class ElasticsearchIndexTest {
    private static final String V1_MAPPING = """
        {
          "tutors-v1-existing": {
            "mappings": {
              "dynamic": "strict",
              "_meta": {"searchSchemaVersion": 1},
              "properties": {
                "id": {"type": "keyword"},
                "profile": {
                  "type": "object",
                  "properties": {
                    "visible": {"type": "boolean"},
                    "fullName": {"type": "text", "index": false},
                    "bio": {"type": "text", "index": false}
                  }
                },
                "skills": {
                  "type": "object",
                  "properties": {
                    "revision": {"type": "long"},
                    "capabilities": {
                      "type": "nested",
                      "properties": {
                        "subjectId": {"type": "keyword"},
                        "gradeIds": {"type": "keyword"},
                        "skillIds": {"type": "keyword"}
                      }
                    }
                  }
                }
              }
            }
          }
        }
        """;
    private static final String ES9_V1_MAPPING = """
        {
          "tutors-v1-existing": {
            "mappings": {
              "dynamic": "strict",
              "_meta": {"searchSchemaVersion": 1},
              "properties": {
                "id": {"type": "keyword"},
                "profile": {
                  "properties": {
                    "visible": {"type": "boolean"},
                    "fullName": {"type": "text", "index": false},
                    "bio": {"type": "text", "index": false}
                  }
                },
                "skills": {
                  "properties": {
                    "revision": {"type": "long"},
                    "capabilities": {
                      "type": "nested",
                      "properties": {
                        "subjectId": {"type": "keyword"},
                        "gradeIds": {"type": "keyword"},
                        "skillIds": {"type": "keyword"}
                      }
                    }
                  }
                }
              }
            }
          }
        }
        """;
    private static final String ADDITIVE_SKILL_IDS = """
        {"properties":{"skills":{"properties":{"skillIds":{"type":"keyword"}}}}}
        """;

    @Test
    void addsOnlyTheOwnerSkillIdsFieldToAValidatedStrictV1Index() {
        var json = new ObjectMapper();
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var index = new ElasticsearchIndex(
                builder.build(), json, "http://localhost", null, Clock.systemUTC(), UUID::randomUUID);

        server.expect(requestTo("http://localhost/_alias/tutors-read"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        "{\"tutors-v1-existing\":{\"aliases\":{\"tutors-read\":{}}}}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://localhost/tutors-v1-existing/_mapping"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(V1_MAPPING, MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://localhost/tutors-v1-existing/_mapping"))
                .andExpect(method(HttpMethod.PUT))
                .andExpect(content().json(ADDITIVE_SKILL_IDS, true))
                .andRespond(withSuccess("{\"acknowledged\":true}", MediaType.APPLICATION_JSON));

        index.initialize(IndexType.TUTORS);

        server.verify();
    }

    @Test
    void addsOwnerSkillIdsWhenElasticsearchOmitsDefaultObjectType() {
        var json = new ObjectMapper();
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var index = new ElasticsearchIndex(
                builder.build(), json, "http://localhost", null, Clock.systemUTC(), UUID::randomUUID);

        server.expect(requestTo("http://localhost/_alias/tutors-read"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        "{\"tutors-v1-existing\":{\"aliases\":{\"tutors-read\":{}}}}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://localhost/tutors-v1-existing/_mapping"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(ES9_V1_MAPPING, MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://localhost/tutors-v1-existing/_mapping"))
                .andExpect(method(HttpMethod.PUT))
                .andExpect(content().json(ADDITIVE_SKILL_IDS, true))
                .andRespond(withSuccess("{\"acknowledged\":true}", MediaType.APPLICATION_JSON));

        index.initialize(IndexType.TUTORS);

        server.verify();
    }

    @Test
    void leavesCompatibleOwnerSkillIdsUntouchedWhenElasticsearchOmitsDefaultObjectType() {
        var json = new ObjectMapper();
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var index = new ElasticsearchIndex(
                builder.build(), json, "http://localhost", null, Clock.systemUTC(), UUID::randomUUID);
        String existingMapping = ES9_V1_MAPPING.replace(
                "\"revision\": {\"type\": \"long\"}",
                "\"skillIds\": {\"type\": \"keyword\"}, \"revision\": {\"type\": \"long\"}");

        server.expect(requestTo("http://localhost/_alias/tutors-read"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        "{\"tutors-v1-existing\":{\"aliases\":{\"tutors-read\":{}}}}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://localhost/tutors-v1-existing/_mapping"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(existingMapping, MediaType.APPLICATION_JSON));

        index.initialize(IndexType.TUTORS);

        server.verify();
    }

    @Test
    void rejectsExplicitNonObjectTypeOnObjectContainersWithoutUpdatingIt() throws Exception {
        var json = new ObjectMapper();
        ObjectNode nestedSkills = (ObjectNode) json.readTree(ES9_V1_MAPPING);
        ((ObjectNode) nestedSkills
                        .path("tutors-v1-existing")
                        .path("mappings")
                        .path("properties")
                        .path("skills"))
                .put("type", "nested");
        ObjectNode flattenedProfile = (ObjectNode) json.readTree(ES9_V1_MAPPING);
        ((ObjectNode) flattenedProfile
                        .path("tutors-v1-existing")
                        .path("mappings")
                        .path("properties")
                        .path("profile"))
                .put("type", "flattened");

        for (ObjectNode incompatible : new ObjectNode[] {nestedSkills, flattenedProfile}) {
            var builder = RestClient.builder();
            var server = MockRestServiceServer.bindTo(builder).build();
            var index = new ElasticsearchIndex(
                    builder.build(), json, "http://localhost", null, Clock.systemUTC(), UUID::randomUUID);

            server.expect(requestTo("http://localhost/_alias/tutors-read"))
                    .andExpect(method(HttpMethod.GET))
                    .andRespond(withSuccess(
                            "{\"tutors-v1-existing\":{\"aliases\":{\"tutors-read\":{}}}}", MediaType.APPLICATION_JSON));
            server.expect(requestTo("http://localhost/tutors-v1-existing/_mapping"))
                    .andExpect(method(HttpMethod.GET))
                    .andRespond(withSuccess(json.writeValueAsString(incompatible), MediaType.APPLICATION_JSON));

            assertThatThrownBy(() -> index.initialize(IndexType.TUTORS))
                    .isInstanceOf(SearchFailure.class)
                    .satisfies(error ->
                            assertThat(((SearchFailure) error).code()).isEqualTo("SEARCH_MAPPING_INCOMPATIBLE"));

            server.verify();
        }
    }

    @Test
    void rejectsDisabledObjectMissingPropertiesOrMissingLeafWithoutUpdatingIt() throws Exception {
        var json = new ObjectMapper();
        ObjectNode disabledSkills = (ObjectNode) json.readTree(ES9_V1_MAPPING);
        ((ObjectNode) disabledSkills
                        .path("tutors-v1-existing")
                        .path("mappings")
                        .path("properties")
                        .path("skills"))
                .put("enabled", false);
        ObjectNode missingSkillsProperties = (ObjectNode) json.readTree(ES9_V1_MAPPING);
        ((ObjectNode) missingSkillsProperties
                        .path("tutors-v1-existing")
                        .path("mappings")
                        .path("properties")
                        .path("skills"))
                .remove("properties");
        ObjectNode missingCapabilitySkillIds = (ObjectNode) json.readTree(ES9_V1_MAPPING);
        ((ObjectNode) missingCapabilitySkillIds
                        .path("tutors-v1-existing")
                        .path("mappings")
                        .path("properties")
                        .path("skills")
                        .path("properties")
                        .path("capabilities")
                        .path("properties"))
                .remove("skillIds");

        for (ObjectNode incompatible :
                new ObjectNode[] {disabledSkills, missingSkillsProperties, missingCapabilitySkillIds}) {
            var builder = RestClient.builder();
            var server = MockRestServiceServer.bindTo(builder).build();
            var index = new ElasticsearchIndex(
                    builder.build(), json, "http://localhost", null, Clock.systemUTC(), UUID::randomUUID);

            server.expect(requestTo("http://localhost/_alias/tutors-read"))
                    .andExpect(method(HttpMethod.GET))
                    .andRespond(withSuccess(
                            "{\"tutors-v1-existing\":{\"aliases\":{\"tutors-read\":{}}}}", MediaType.APPLICATION_JSON));
            server.expect(requestTo("http://localhost/tutors-v1-existing/_mapping"))
                    .andExpect(method(HttpMethod.GET))
                    .andRespond(withSuccess(json.writeValueAsString(incompatible), MediaType.APPLICATION_JSON));

            assertThatThrownBy(() -> index.initialize(IndexType.TUTORS))
                    .isInstanceOf(SearchFailure.class)
                    .satisfies(error ->
                            assertThat(((SearchFailure) error).code()).isEqualTo("SEARCH_MAPPING_INCOMPATIBLE"));

            server.verify();
        }
    }

    @Test
    void refusesStrictV2AliasWithoutSendingTheV1Mapping() {
        var json = new ObjectMapper();
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var index = new ElasticsearchIndex(
                builder.build(), json, "http://localhost", null, Clock.systemUTC(), UUID::randomUUID);

        server.expect(requestTo("http://localhost/_alias/tutors-read"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        "{\"tutors-v2-strict\":{\"aliases\":{\"tutors-read\":{}}}}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> index.initialize(IndexType.TUTORS))
                .isInstanceOf(SearchFailure.class)
                .satisfies(error ->
                        assertThat(((SearchFailure) error).code()).isEqualTo("SEARCH_MAPPING_UNSUPPORTED_GENERATION"));

        server.verify();
    }

    @Test
    void treatsMissingConcreteMappingAsIncompatibleWithoutBootstrappingAlias() {
        var json = new ObjectMapper();
        var builder = RestClient.builder().defaultStatusHandler(HttpStatusCode::isError, (request, response) -> {
            throw new RemoteServiceException(
                    response.getStatusCode(), ProblemDetail.forStatus(response.getStatusCode()));
        });
        var server = MockRestServiceServer.bindTo(builder).build();
        var index = new ElasticsearchIndex(
                builder.build(), json, "http://localhost", null, Clock.systemUTC(), UUID::randomUUID);

        server.expect(requestTo("http://localhost/_alias/tutors-read"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        "{\"tutors-v1-existing\":{\"aliases\":{\"tutors-read\":{}}}}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://localhost/tutors-v1-existing/_mapping"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThatThrownBy(() -> index.initialize(IndexType.TUTORS))
                .isInstanceOf(SearchFailure.class)
                .satisfies(
                        error -> assertThat(((SearchFailure) error).code()).isEqualTo("SEARCH_MAPPING_INCOMPATIBLE"));

        server.verify();
    }

    @Test
    void leavesAnAlreadyCompatibleOwnerSkillIdsMappingUntouched() {
        var json = new ObjectMapper();
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var index = new ElasticsearchIndex(
                builder.build(), json, "http://localhost", null, Clock.systemUTC(), UUID::randomUUID);
        String existingMapping = V1_MAPPING.replace(
                "\"revision\": {\"type\": \"long\"}",
                "\"skillIds\": {\"type\": \"keyword\"}, \"revision\": {\"type\": \"long\"}");

        server.expect(requestTo("http://localhost/_alias/tutors-read"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        "{\"tutors-v1-existing\":{\"aliases\":{\"tutors-read\":{}}}}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://localhost/tutors-v1-existing/_mapping"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(existingMapping, MediaType.APPLICATION_JSON));

        index.initialize(IndexType.TUTORS);

        server.verify();
    }

    @Test
    void rejectsAnIncompatibleOwnerSkillIdsMappingWithoutUpdatingIt() {
        var json = new ObjectMapper();
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var index = new ElasticsearchIndex(
                builder.build(), json, "http://localhost", null, Clock.systemUTC(), UUID::randomUUID);
        String incompatibleMapping = V1_MAPPING.replace(
                "\"revision\": {\"type\": \"long\"}",
                "\"skillIds\": {\"type\": \"text\"}, \"revision\": {\"type\": \"long\"}");

        server.expect(requestTo("http://localhost/_alias/tutors-read"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        "{\"tutors-v1-existing\":{\"aliases\":{\"tutors-read\":{}}}}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://localhost/tutors-v1-existing/_mapping"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(incompatibleMapping, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> index.initialize(IndexType.TUTORS))
                .isInstanceOf(SearchFailure.class)
                .satisfies(error -> assertThat(((SearchFailure) error).code()).isEqualTo("SEARCH_MAPPING_CONFLICT"));

        server.verify();
    }

    @Test
    void rejectsAnUnindexedOwnerSkillIdsKeywordMappingWithoutUpdatingIt() {
        var json = new ObjectMapper();
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var index = new ElasticsearchIndex(
                builder.build(), json, "http://localhost", null, Clock.systemUTC(), UUID::randomUUID);
        String unindexedMapping = V1_MAPPING.replace(
                "\"revision\": {\"type\": \"long\"}",
                "\"skillIds\": {\"type\": \"keyword\", \"index\": false}, " + "\"revision\": {\"type\": \"long\"}");

        server.expect(requestTo("http://localhost/_alias/tutors-read"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        "{\"tutors-v1-existing\":{\"aliases\":{\"tutors-read\":{}}}}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("http://localhost/tutors-v1-existing/_mapping"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(unindexedMapping, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> index.initialize(IndexType.TUTORS))
                .isInstanceOf(SearchFailure.class)
                .satisfies(error -> assertThat(((SearchFailure) error).code()).isEqualTo("SEARCH_MAPPING_CONFLICT"));

        server.verify();
    }

    @Test
    void rejectsIncompatibleOrUnindexedOwnerSkillIdsWhenElasticsearchOmitsDefaultObjectType() throws Exception {
        var json = new ObjectMapper();
        ObjectNode textSkillIds = (ObjectNode) json.readTree(ES9_V1_MAPPING);
        ((ObjectNode) textSkillIds
                        .path("tutors-v1-existing")
                        .path("mappings")
                        .path("properties")
                        .path("skills")
                        .path("properties"))
                .putObject("skillIds")
                .put("type", "text");
        ObjectNode unindexedSkillIds = (ObjectNode) json.readTree(ES9_V1_MAPPING);
        ((ObjectNode) unindexedSkillIds
                        .path("tutors-v1-existing")
                        .path("mappings")
                        .path("properties")
                        .path("skills")
                        .path("properties"))
                .putObject("skillIds")
                .put("type", "keyword")
                .put("index", false);

        for (ObjectNode conflicting : new ObjectNode[] {textSkillIds, unindexedSkillIds}) {
            var builder = RestClient.builder();
            var server = MockRestServiceServer.bindTo(builder).build();
            var index = new ElasticsearchIndex(
                    builder.build(), json, "http://localhost", null, Clock.systemUTC(), UUID::randomUUID);

            server.expect(requestTo("http://localhost/_alias/tutors-read"))
                    .andExpect(method(HttpMethod.GET))
                    .andRespond(withSuccess(
                            "{\"tutors-v1-existing\":{\"aliases\":{\"tutors-read\":{}}}}", MediaType.APPLICATION_JSON));
            server.expect(requestTo("http://localhost/tutors-v1-existing/_mapping"))
                    .andExpect(method(HttpMethod.GET))
                    .andRespond(withSuccess(json.writeValueAsString(conflicting), MediaType.APPLICATION_JSON));

            assertThatThrownBy(() -> index.initialize(IndexType.TUTORS))
                    .isInstanceOf(SearchFailure.class)
                    .satisfies(
                            error -> assertThat(((SearchFailure) error).code()).isEqualTo("SEARCH_MAPPING_CONFLICT"));

            server.verify();
        }
    }
}
