package com.tutornet.search.adapter.out.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.search.domain.IndexType;
import java.time.Clock;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class ElasticsearchIndexTest {

    @Test
    void initializesCurrentAliasWithAdditiveMappingForExistingStrictIndex() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        ElasticsearchIndex index = new ElasticsearchIndex(
                builder.build(), mapper, "http://localhost", null, Clock.systemUTC(), UUID::randomUUID);

        server.expect(requestTo("http://localhost/_alias/tutors-read"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(
                        "{\"tutors-v1-existing\":{\"aliases\":{\"tutors-read\":{}}}}", MediaType.APPLICATION_JSON));

        JsonNode properties;
        try (var stream = new ClassPathResource("search/tutors-v1.json").getInputStream()) {
            properties = mapper.readTree(stream).path("mappings").path("properties");
        }
        JsonNode expected = mapper.createObjectNode().set("properties", properties);
        assertThat(properties
                        .path("skills")
                        .path("properties")
                        .path("skillIds")
                        .path("type")
                        .asText())
                .isEqualTo("keyword");

        server.expect(requestTo("http://localhost/tutors-v1-existing/_mapping"))
                .andExpect(method(HttpMethod.PUT))
                .andExpect(content().json(expected.toString()))
                .andRespond(withSuccess("{\"acknowledged\":true}", MediaType.APPLICATION_JSON));

        index.initialize(IndexType.TUTORS);

        server.verify();
    }
}
