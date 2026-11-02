package com.company.microservice.platform.httpclient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.company.microservice.platform.configuration.HttpClientProperties;
import com.company.microservice.platform.context.RequestContext;
import com.company.microservice.platform.context.RequestContextHolder;
import java.time.Duration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.ObjectMapper;

class RestClientConfigurationTest {

    @Test
    void createsPlatformRestClientWithBootManagedBuilder() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(RestClientAutoConfiguration.class))
                .withUserConfiguration(RestClientConfiguration.class)
                .withBean(HttpClientProperties.class, () -> new HttpClientProperties(null, null))
                .withBean(ObjectMapper.class, ObjectMapper::new)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(RestClient.Builder.class);
                    assertThat(context).hasBean("platformRestClient");
                });
    }

    private RestClient.Builder spyBuilder;
    private MockRestServiceServer server;
    private ObjectMapper objectMapper;
    private HttpClientProperties properties;
    private RestClient restClient;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        spyBuilder = Mockito.spy(builder);
        server = MockRestServiceServer.bindTo(spyBuilder).build();
        Mockito.doReturn(spyBuilder).when(spyBuilder).requestFactory(Mockito.any());

        objectMapper = tools.jackson.databind.json.JsonMapper.builder()
                .findAndAddModules()
                .build();
        properties = new HttpClientProperties(Duration.ofSeconds(2), Duration.ofSeconds(5));
        restClient = new RestClientConfiguration().platformRestClient(spyBuilder, properties, objectMapper);
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.clear();
    }

    @Test
    void testHeaderPropagation() {
        RequestContextHolder.set(
                new RequestContext("req-test-123", "corr-test-456", "trace-1", "span-1", "user-1", "en"));

        server.expect(requestTo("http://localhost/test-api"))
                .andExpect(header("X-Request-Id", "req-test-123"))
                .andExpect(header("X-Correlation-Id", "corr-test-456"))
                .andRespond(withSuccess("{\"status\":\"ok\"}", MediaType.APPLICATION_JSON));

        String result =
                restClient.get().uri("http://localhost/test-api").retrieve().body(String.class);

        assertThat(result).contains("ok");
        server.verify();
    }

    @Test
    void testRemoteProblemDetailMappingOnNon2xxResponse() {
        server.expect(requestTo("http://localhost/error-api"))
                .andRespond(
                        withStatus(HttpStatus.BAD_REQUEST)
                                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                                .body(
                                        "{\"type\":\"about:blank\",\"title\":\"Bad Request\",\"status\":400,\"detail\":\"Invalid payload parameter\"}"));

        RemoteServiceException ex = assertThrows(RemoteServiceException.class, () -> restClient
                .get()
                .uri("http://localhost/error-api")
                .retrieve()
                .toBodilessEntity());

        assertThat(ex.status()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(ex.problem()).isNotNull();
        assertThat(ex.problem().getDetail()).isEqualTo("Invalid payload parameter");
        assertThat(ex.getMessage()).isEqualTo("Invalid payload parameter");
        server.verify();
    }

    @Test
    void testNon2xxResponseWithoutProblemDetailBody() {
        server.expect(requestTo("http://localhost/raw-500"))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR)
                        .contentType(MediaType.TEXT_PLAIN)
                        .body("Internal Server Error"));

        RemoteServiceException ex = assertThrows(RemoteServiceException.class, () -> restClient
                .get()
                .uri("http://localhost/raw-500")
                .retrieve()
                .toBodilessEntity());

        assertThat(ex.status()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(ex.problem()).isNull();
        assertThat(ex.getMessage()).isEqualTo("Remote service call failed");
        server.verify();
    }

    @Test
    void testTimeoutSettingsConfiguration() {
        HttpClientProperties customProps = new HttpClientProperties(Duration.ofSeconds(3), Duration.ofSeconds(7));
        assertThat(customProps.connectTimeout()).isEqualTo(Duration.ofSeconds(3));
        assertThat(customProps.readTimeout()).isEqualTo(Duration.ofSeconds(7));

        HttpClientProperties defaultProps = new HttpClientProperties(null, null);
        assertThat(defaultProps.connectTimeout()).isEqualTo(Duration.ofSeconds(2));
        assertThat(defaultProps.readTimeout()).isEqualTo(Duration.ofSeconds(5));

        RestClient client =
                new RestClientConfiguration().platformRestClient(RestClient.builder(), customProps, objectMapper);
        assertThat(client).isNotNull();
    }
}
