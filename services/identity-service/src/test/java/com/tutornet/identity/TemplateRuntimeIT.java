package com.tutornet.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.identity.platform.clientlog.ClientLogIngestionService;
import com.tutornet.identity.platform.configuration.IdempotencyProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(
        classes = IdentityApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"logging.file.name=target/test-logs/runtime.log", "platform.security.mode=DENY_ALL"})
class TemplateRuntimeIT {
    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:18-alpine");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", postgres::getJdbcUrl);
        properties.add("spring.datasource.username", postgres::getUsername);
        properties.add("spring.datasource.password", postgres::getPassword);
    }

    @Value("${local.server.port}")
    int port;

    @Autowired
    RestClient platformRestClient;

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    ObjectProvider<ClientLogIngestionService> clientLogs;

    @Autowired
    IdempotencyProperties idempotency;

    @Test
    void documentationRemainsDisabledByDefault() throws Exception {
        var client = java.net.http.HttpClient.newHttpClient();
        for (String path : java.util.List.of("/v3/api-docs", "/swagger-ui/index.html")) {
            var response = client.send(
                    java.net.http.HttpRequest.newBuilder(java.net.URI.create("http://localhost:" + port + path))
                            .GET()
                            .build(),
                    java.net.http.HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).isIn(401, 403, 404);
        }
    }

    @Test
    void defaultTemplateStartsWithRealPlatformWiringAndHealthyDatabase() {
        assertThat(clientLogs.getIfAvailable()).isNull();
        assertThat(objectMapper).isNotNull();
        assertThat(idempotency.enabled()).isFalse();
        String response = platformRestClient
                .get()
                .uri("http://localhost:" + port + "/actuator/health")
                .retrieve()
                .body(String.class);
        assertThat(response).contains("\"status\":\"UP\"");
    }
}
