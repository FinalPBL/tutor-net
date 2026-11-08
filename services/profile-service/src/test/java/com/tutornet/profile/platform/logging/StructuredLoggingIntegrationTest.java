package com.tutornet.profile.platform.logging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.core.status.Status;
import com.tutornet.profile.platform.configuration.ObservabilityProperties;
import com.tutornet.profile.platform.context.RequestContextHolder;
import com.tutornet.profile.platform.id.IdGenerator;
import com.tutornet.profile.platform.web.HttpAccessLogFilter;
import com.tutornet.profile.platform.web.RequestContextFilter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.slf4j.event.Level;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(
        classes = {
            StructuredLoggingIntegrationTest.LoggingTestConfiguration.class,
            StructuredLoggingIntegrationTest.TechnicalEventController.class,
            PlatformEventLogger.class,
            RequestContextFilter.class,
            HttpAccessLogFilter.class
        },
        properties = {
            "logging.file.name=target/p0-t03r/structured-logging-test.log",
            "logging.structured.format.console=logstash",
            "logging.structured.format.file=logstash",
            "platform.observability.slow-request-threshold=1h"
        })
@ExtendWith(OutputCaptureExtension.class)
@DirtiesContext
class StructuredLoggingIntegrationTest {
    private static final Path LOG_FILE = Path.of("target/p0-t03r/structured-logging-test.log");
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private RequestContextFilter requestContextFilter;

    @Autowired
    private HttpAccessLogFilter accessLogFilter;

    private MockMvc mockMvc;
    private int statusCountBeforeRequest;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(requestContextFilter, accessLogFilter)
                .build();
        Files.createDirectories(LOG_FILE.getParent());
        Files.writeString(LOG_FILE, "");
        statusCountBeforeRequest =
                loggerContext().getStatusManager().getCopyOfStatusList().size();
    }

    @Test
    void requestAndAccessEventsAreValidJsonWithSingleCorrelationFields(CapturedOutput output) throws Exception {
        mockMvc.perform(get("/test/technical-log")
                        .header(RequestContextFilter.REQUEST_ID_HEADER, "request-logging-test")
                        .header(RequestContextFilter.CORRELATION_ID_HEADER, "correlation-logging-test")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk());

        assertThat(MDC.getCopyOfContextMap()).isNullOrEmpty();
        assertThat(RequestContextHolder.current()).isEmpty();
        assertThat(loggerContext().getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME).getAppender("CONSOLE"))
                .isNotNull();
        assertThat(loggerContext().getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME).getAppender("FILE"))
                .isNotNull();

        List<String> consoleEvents = eventLines(output.getOut());
        assertEvent(consoleEvents, "Request-scoped technical event");
        assertEvent(consoleEvents, "HTTP request completed");

        await().untilAsserted(() -> {
            List<String> fileEvents = eventLines(Files.readString(LOG_FILE));
            assertEvent(fileEvents, "Request-scoped technical event");
            assertEvent(fileEvents, "HTTP request completed");
        });

        List<Status> newErrors = loggerContext().getStatusManager().getCopyOfStatusList().stream()
                .skip(statusCountBeforeRequest)
                .filter(status -> status.getLevel() == Status.ERROR)
                .toList();
        assertThat(newErrors).isEmpty();
    }

    private void assertEvent(List<String> lines, String message) {
        String raw = lines.stream()
                .filter(line -> line.contains("\"message\":\"" + message + "\""))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing structured event: " + message));
        JsonNode event = JSON.readTree(raw);
        assertThat(event.get("requestId").asString()).isEqualTo("request-logging-test");
        assertThat(event.get("correlationId").asString()).isEqualTo("correlation-logging-test");
        assertThat(count(raw, "\"requestId\"")).isEqualTo(1);
        assertThat(count(raw, "\"correlationId\"")).isEqualTo(1);
        assertThat(event.get("eventType").asString()).isNotBlank();
        assertThat(event.get("source").asString()).isEqualTo("BACKEND");
        assertThat(event.get("level").asString()).isNotBlank();
        assertThat(event.get("@timestamp").asString()).isNotBlank();
    }

    private List<String> eventLines(String output) {
        return output.lines()
                .map(String::trim)
                .filter(line -> line.startsWith("{") && line.endsWith("}"))
                .filter(line -> line.contains("\"logger_name\":\"platform.events\""))
                .toList();
    }

    private int count(String value, String token) {
        return (value.length() - value.replace(token, "").length()) / token.length();
    }

    private LoggerContext loggerContext() {
        return (LoggerContext) LoggerFactory.getILoggerFactory();
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EnableWebMvc
    @EnableConfigurationProperties(ObservabilityProperties.class)
    static class LoggingTestConfiguration {
        @Bean
        Clock clock() {
            return Clock.systemUTC();
        }

        @Bean
        IdGenerator idGenerator() {
            return UUID::randomUUID;
        }
    }

    @RestController
    static class TechnicalEventController {
        private final PlatformEventLogger logger;

        TechnicalEventController(PlatformEventLogger logger) {
            this.logger = logger;
        }

        @GetMapping("/test/technical-log")
        Map<String, String> emit() {
            var context = RequestContextHolder.current().orElseThrow();
            Instant now = Instant.now();
            logger.log(new PlatformLogEvent(
                    now,
                    now,
                    LogSource.BACKEND,
                    Level.INFO,
                    LogEventType.APPLICATION,
                    "TEST_TECHNICAL_EVENT",
                    "Request-scoped technical event",
                    context.requestId(),
                    context.correlationId(),
                    context.traceId(),
                    context.spanId(),
                    context.actorId(),
                    getClass().getName(),
                    "emit",
                    1L,
                    null,
                    null,
                    Map.of("safeField", "safe-value")));
            return Map.of("status", "ok");
        }
    }
}
