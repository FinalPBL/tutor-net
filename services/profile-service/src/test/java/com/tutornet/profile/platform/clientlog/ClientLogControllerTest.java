package com.tutornet.profile.platform.clientlog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tutornet.profile.adapter.in.web.clientlog.ClientLogController;
import com.tutornet.profile.platform.configuration.ObservabilityProperties;
import com.tutornet.profile.platform.security.CurrentActor;
import com.tutornet.profile.platform.security.CurrentActorProvider;
import com.tutornet.profile.platform.web.error.ApiProblemFactory;
import com.tutornet.profile.platform.web.error.GlobalExceptionHandler;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.ObjectMapper;

class ClientLogControllerTest {
    private ClientLogIngestionService service;
    private ClientLogRateLimiter rateLimiter;
    private MockMvc mockMvc;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        service = mock(ClientLogIngestionService.class);
        rateLimiter = mock(ClientLogRateLimiter.class);
        when(rateLimiter.tryAcquire(anyString(), any())).thenReturn(true);

        ObservabilityProperties properties = new ObservabilityProperties(
                Duration.ofSeconds(1),
                Duration.ofMillis(500),
                new ObservabilityProperties.ClientLogging(true, 100, 524_288, 1024));
        ApiProblemFactory problemFactory = new ApiProblemFactory();
        CurrentActorProvider actorProvider = () -> new CurrentActor("user-1", Set.of("ROLE_USER"), true);

        ClientLogController controller =
                new ClientLogController(service, properties, rateLimiter, problemFactory, actorProvider);

        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler(problemFactory))
                .build();

        objectMapper = tools.jackson.databind.json.JsonMapper.builder()
                .findAndAddModules()
                .build();
    }

    @Test
    void acceptsValidLogBatch() throws Exception {
        ClientLogEntryRequest entry = new ClientLogEntryRequest(
                Instant.now(), "INFO", "User logged in", "login", Map.of("browser", "Chrome"));
        ClientLogBatchRequest batch = new ClientLogBatchRequest(List.of(entry));

        mockMvc.perform(post("/api/v1/client-logs/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(batch)))
                .andExpect(status().isAccepted());

        verify(service).ingest(any());
    }

    @Test
    void rejectsOversizedBatch() throws Exception {
        List<ClientLogEntryRequest> entries = new ArrayList<>();
        for (int i = 0; i < 101; i++) {
            entries.add(new ClientLogEntryRequest(Instant.now(), "INFO", "Message " + i, "action", Map.of()));
        }
        ClientLogBatchRequest batch = new ClientLogBatchRequest(entries);

        mockMvc.perform(post("/api/v1/client-logs/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(batch)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsInvalidMessageLength() throws Exception {
        String oversizedMsg = "a".repeat(1025);
        ClientLogEntryRequest entry =
                new ClientLogEntryRequest(Instant.now(), "INFO", oversizedMsg, "action", Map.of());
        ClientLogBatchRequest batch = new ClientLogBatchRequest(List.of(entry));

        mockMvc.perform(post("/api/v1/client-logs/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(batch)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsUnsupportedClientLogLevel() throws Exception {
        String payload = """
                {"events":[{"timestamp":"2026-09-08T10:00:00Z","level":"NOTICE","message":"event"}]}
                """;

        mockMvc.perform(post("/api/v1/client-logs/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isBadRequest());
    }

    @Test
    void returns429WithProblemDetailWhenRateLimited() throws Exception {
        when(rateLimiter.tryAcquire(anyString(), any())).thenReturn(false);

        ClientLogEntryRequest entry = new ClientLogEntryRequest(Instant.now(), "INFO", "User click", "click", Map.of());
        ClientLogBatchRequest batch = new ClientLogBatchRequest(List.of(entry));

        mockMvc.perform(post("/api/v1/client-logs/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Forwarded-For", "192.168.1.100")
                        .content(objectMapper.writeValueAsString(batch)))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.title").value("Too Many Requests"))
                .andExpect(jsonPath("$.code").value("TOO_MANY_REQUESTS"));
    }

    @Test
    void usesRemoteAddrInsteadOfRawXForwardedForHeader() throws Exception {
        ClientLogEntryRequest entry = new ClientLogEntryRequest(Instant.now(), "INFO", "User click", "click", Map.of());
        ClientLogBatchRequest batch = new ClientLogBatchRequest(List.of(entry));

        mockMvc.perform(post("/api/v1/client-logs/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("X-Forwarded-For", "203.0.113.195")
                        .content(objectMapper.writeValueAsString(batch)))
                .andExpect(status().isAccepted());

        verify(rateLimiter).tryAcquire(eq("127.0.0.1"), eq("user-1"));
    }

    @Test
    void defaultClientLogRateLimiterLimitsRequests() {
        DefaultClientLogRateLimiter limiter = new DefaultClientLogRateLimiter(2);
        assertThat(limiter.tryAcquire("127.0.0.1", "user-1")).isTrue();
        assertThat(limiter.tryAcquire("127.0.0.1", "user-1")).isTrue();
        assertThat(limiter.tryAcquire("127.0.0.1", "user-1")).isFalse();
    }
}
