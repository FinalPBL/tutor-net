package com.tutornet.socialcontent.platform.clientlog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.tutornet.socialcontent.adapter.in.web.clientlog.ClientLogController;
import com.tutornet.socialcontent.platform.configuration.ObservabilityProperties;
import com.tutornet.socialcontent.platform.security.CurrentActor;
import com.tutornet.socialcontent.platform.security.CurrentActorProvider;
import com.tutornet.socialcontent.platform.web.error.ApiProblemFactory;
import com.tutornet.socialcontent.platform.web.error.GlobalExceptionHandler;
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

class ClientLogControllerTest {
    private ClientLogIngestionService service;
    private ClientLogRateLimiter rateLimiter;
    private MockMvc mockMvc;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        service = mock(ClientLogIngestionService.class);
        rateLimiter = mock(ClientLogRateLimiter.class);
        when(rateLimiter.tryAcquire(any(), any())).thenReturn(true);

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

        objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());
    }

    @Test
    void acceptsValidLogBatch() throws Exception {
        ClientLogEntryRequest entry = new ClientLogEntryRequest(Instant.now(), "INFO", "User logged in", "login", null);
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
    void rejectsConfiguredBatchLimitBeforeDtoMaximum() throws Exception {
        ObservabilityProperties properties = new ObservabilityProperties(
                Duration.ofSeconds(1),
                Duration.ofMillis(500),
                new ObservabilityProperties.ClientLogging(true, 1, 524_288, 1024));
        ClientLogController controller = new ClientLogController(
                service,
                properties,
                rateLimiter,
                new ApiProblemFactory(),
                () -> new CurrentActor("user-1", Set.of("ROLE_USER"), true));
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler(new ApiProblemFactory()))
                .build();
        ClientLogBatchRequest batch = new ClientLogBatchRequest(List.of(
                new ClientLogEntryRequest(Instant.now(), "INFO", "one", "action", Map.of()),
                new ClientLogEntryRequest(Instant.now(), "INFO", "two", "action", Map.of())));

        mockMvc.perform(post("/api/v1/client-logs/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(batch)))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.code").value("CLIENT_LOG_BATCH_TOO_LARGE"));
        verify(service, never()).ingest(any());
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
    void returns429WithProblemDetailWhenRateLimited() throws Exception {
        when(rateLimiter.tryAcquire(any(), any())).thenReturn(false);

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
    void usesAnonymousRateLimitKeyWhenRemoteAddressIsBlank() throws Exception {
        CurrentActorProvider anonymousActorProvider = () -> new CurrentActor("anonymousUser", Set.of(), false);
        ClientLogController controller = new ClientLogController(
                service,
                new ObservabilityProperties(
                        Duration.ofSeconds(1),
                        Duration.ofMillis(500),
                        new ObservabilityProperties.ClientLogging(true, 100, 524_288, 1024)),
                rateLimiter,
                new ApiProblemFactory(),
                anonymousActorProvider);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler(new ApiProblemFactory()))
                .build();
        ClientLogEntryRequest entry = new ClientLogEntryRequest(Instant.now(), "INFO", "User click", "click", Map.of());
        ClientLogBatchRequest batch = new ClientLogBatchRequest(List.of(entry));

        mockMvc.perform(post("/api/v1/client-logs/batch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .with(request -> {
                            request.setRemoteAddr("");
                            return request;
                        })
                        .content(objectMapper.writeValueAsString(batch)))
                .andExpect(status().isAccepted());

        verify(rateLimiter).tryAcquire(isNull(), isNull());
    }

    @Test
    void defaultClientLogRateLimiterUsesAnonymousKeyWhenClientAndActorAreMissing() {
        DefaultClientLogRateLimiter limiter = new DefaultClientLogRateLimiter(1);

        assertThat(limiter.tryAcquire(null, null)).isTrue();
        assertThat(limiter.tryAcquire("", "")).isFalse();
    }

    @Test
    void defaultClientLogRateLimiterLimitsRequests() {
        DefaultClientLogRateLimiter limiter = new DefaultClientLogRateLimiter(1);
        assertThat(limiter.tryAcquire("127.0.0.1", "user-1")).isTrue();
        assertThat(limiter.tryAcquire("127.0.0.1", "user-1")).isFalse();
    }
}
