package com.tutornet.profile.platform.idempotency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.tutornet.profile.platform.configuration.IdempotencyProperties;
import com.tutornet.profile.platform.security.CurrentActor;
import com.tutornet.profile.platform.web.error.ApiProblemFactory;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import org.apache.catalina.startup.Tomcat;
import org.apache.tomcat.util.descriptor.web.ErrorPage;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerExecutionChain;
import org.springframework.web.servlet.HandlerMapping;
import tools.jackson.databind.json.JsonMapper;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class IdempotencyServletResponseTest {
    private static final String BODY = "stale:" + "x".repeat(16_378);
    private static final Duration TTL = Duration.ofMinutes(1);
    private final Map<String, IdempotencyRecordJpaEntity> rows = new ConcurrentHashMap<>();
    private final AtomicReference<Instant> now = new AtomicReference<>();
    private final AtomicReference<Throwable> failure = new AtomicReference<>();
    private final AtomicBoolean committedBeforeOperation = new AtomicBoolean();
    private final AtomicInteger mutations = new AtomicInteger();
    private final HttpClient client = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .connectTimeout(Duration.ofSeconds(5))
            .build();
    private volatile IdempotencyFilter filter;
    private Tomcat tomcat;
    private URI endpoint;

    @BeforeAll
    void startTomcat(@TempDir Path directory) throws Exception {
        tomcat = new Tomcat();
        tomcat.setBaseDir(directory.toString());
        tomcat.setPort(0);
        tomcat.getConnector().setProperty("address", "127.0.0.1");
        var context = tomcat.addContext("", directory.toString());
        Tomcat.addServlet(context, "mutation", new HttpServlet() {
            @Override
            protected void doPost(HttpServletRequest request, HttpServletResponse response)
                    throws ServletException, IOException {
                filter.doFilter(request, response, (req, res) -> {
                    mutations.incrementAndGet();
                    respond((HttpServletRequest) req, (HttpServletResponse) res);
                });
            }
        });
        context.addServletMappingDecoded("/outcome", "mutation");
        Tomcat.addServlet(context, "containerError", new HttpServlet() {
            @Override
            protected void service(HttpServletRequest request, HttpServletResponse response) throws IOException {
                response.getWriter().write("container-error:" + response.getStatus());
            }
        });
        context.addServletMappingDecoded("/container-error", "containerError");
        for (int status : new int[] {400, 500}) {
            ErrorPage page = new ErrorPage();
            page.setErrorCode(status);
            page.setLocation("/container-error");
            context.addErrorPage(page);
        }
        tomcat.start();
        endpoint = URI.create("http://127.0.0.1:" + tomcat.getConnector().getLocalPort() + "/outcome");
    }

    @AfterAll
    void stopTomcat() throws Exception {
        if (tomcat != null) {
            tomcat.stop();
            tomcat.destroy();
        }
    }

    @BeforeEach
    void prepareStoreAndFilter() throws Exception {
        rows.clear();
        now.set(Instant.parse("2026-11-04T00:00:00Z"));
        failure.set(null);
        committedBeforeOperation.set(false);
        mutations.set(0);
        Clock clock = mock(Clock.class);
        when(clock.instant()).thenAnswer(invocation -> now.get());
        IdempotencyRecordRepository repository = mock(IdempotencyRecordRepository.class);
        when(repository.findByOperationScopeAndCallerScopeAndKey(any(), any(), any()))
                .thenAnswer(invocation -> Optional.ofNullable(rows.get(invocation.getArgument(2, String.class))));
        when(repository.insertIfNotExists(any(), any(), any(), any(), any(), any(), any()))
                .thenAnswer(invocation -> rows.putIfAbsent(
                                        invocation.getArgument(3),
                                        new IdempotencyRecordJpaEntity(
                                                invocation.getArgument(0),
                                                invocation.getArgument(1),
                                                invocation.getArgument(2),
                                                invocation.getArgument(3),
                                                invocation.getArgument(4),
                                                invocation.getArgument(5),
                                                invocation.getArgument(6)))
                                == null
                        ? 1
                        : 0);
        when(repository.completeIfInProgress(
                        any(), any(), any(), any(), org.mockito.ArgumentMatchers.anyInt(), any(), any()))
                .thenAnswer(invocation -> {
                    IdempotencyRecordJpaEntity row = rows.get(invocation.getArgument(2, String.class));
                    row.setState("COMPLETED");
                    row.setResponseBody(invocation.getArgument(6));
                    return 1;
                });
        HandlerMethod handler = new HandlerMethod(new Mutation(), Mutation.class.getMethod("mutate"));
        HandlerMapping mappings = request -> new HandlerExecutionChain(handler);
        filter = new IdempotencyFilter(
                new IdempotencyStore(repository, clock),
                new IdempotencySupport(),
                () -> new CurrentActor("actor-1", Set.of("ROLE_USER"), true),
                new IdempotencyProperties(true, TTL, 1024, 262_144),
                new ApiProblemFactory(),
                JsonMapper.builder().findAndAddModules().build(),
                List.of(mappings));
    }

    static Stream<Arguments> clearingOutcomes() {
        return Stream.of("error", "errorMessage", "redirect", "redirectStatus", "redirectClear", "redirectAll")
                .flatMap(operation -> Stream.of(false, true).map(writer -> Arguments.of(operation, writer)));
    }

    @ParameterizedTest(name = "{0}, writer={1}")
    @MethodSource("clearingOutcomes")
    void replacesCapturedBodyWithoutPrematureCommit(String operation, boolean writer) throws Exception {
        HttpResponse<String> response = request(operation, writer, false, "key");

        assertThat(failure.get()).isNull();
        assertThat(committedBeforeOperation).isFalse();
        int expectedStatus =
                switch (operation) {
                    case "error" -> 400;
                    case "errorMessage" -> 500;
                    case "redirectStatus", "redirectAll" -> 307;
                    default -> 302;
                };
        assertThat(response.statusCode()).isEqualTo(expectedStatus);
        assertThat(response.headers().firstValue("X-Lifecycle")).contains("preserved");
        if (operation.startsWith("error")) {
            assertThat(response.body()).isEqualTo("container-error:" + expectedStatus);
        } else {
            assertThat(response.headers().firstValue("Location")).contains("/destination");
            assertThat(response.body()).doesNotContain("stale:", "x".repeat(128));
        }
        assertUnreplayableClaim();
        System.out.printf(
                "SERVLET clearing %s writer=%s status=%d bytes=%d%n",
                operation, writer, response.statusCode(), response.body().length());
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"retain", "retainStatus"})
    void nonClearingRedirectRetainsBodyOnceEvenWithContentLength(String operation) throws Exception {
        HttpResponse<String> response = request(operation, true, false, "key");

        assertThat(failure.get()).isNull();
        assertThat(committedBeforeOperation).isFalse();
        assertThat(response.statusCode()).isEqualTo(operation.equals("retain") ? 302 : 307);
        assertThat(response.headers().firstValue("Location")).contains("/destination");
        assertThat(response.body()).isEqualTo(BODY);
        assertUnreplayableClaim();
        System.out.printf(
                "SERVLET retaining %s status=%d bytes=%d%n",
                operation, response.statusCode(), response.body().length());
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(
            strings = {
                "error",
                "errorMessage",
                "redirect",
                "redirectStatus",
                "redirectClear",
                "redirectAll",
                "retain",
                "retainStatus"
            })
    void genuinelyCommittedResponseStillRejectsReplacement(String operation) throws Exception {
        HttpResponse<String> response = request(operation, false, true, "key");

        assertThat(committedBeforeOperation).isTrue();
        assertThat(failure.get()).isInstanceOf(IllegalStateException.class);
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(BODY);
        assertThat(response.headers().firstValue("Location")).isEmpty();
        assertUnreplayableClaim();
    }

    @Test
    void nonReplayableOutcomeCannotReplaySupersededBodyAndExpiresNormally() throws Exception {
        assertThat(request("redirect", false, false, "key").statusCode()).isEqualTo(302);
        assertUnreplayableClaim();
        HttpResponse<String> retry = request("redirect", false, false, "key");
        assertThat(retry.statusCode()).isEqualTo(409);
        assertThat(retry.body()).contains("IDEMPOTENCY_IN_PROGRESS").doesNotContain("stale:");
        assertThat(mutations).hasValue(1);

        now.updateAndGet(instant -> instant.plus(TTL).plusSeconds(1));
        assertThat(request("redirect", false, false, "key").statusCode()).isEqualTo(302);
        assertThat(mutations).hasValue(2);
        assertUnreplayableClaim();
    }

    private void assertUnreplayableClaim() {
        assertThat(rows.get("key").getState()).isEqualTo("IN_PROGRESS");
        assertThat(rows.get("key").getResponseBody()).isNull();
    }

    private HttpResponse<String> request(String operation, boolean writer, boolean committed, String key)
            throws Exception {
        URI uri = URI.create(endpoint + "?operation=" + operation + "&writer=" + writer + "&committed=" + committed);
        return client.sendAsync(
                        HttpRequest.newBuilder(uri)
                                .timeout(Duration.ofSeconds(10))
                                .header("Idempotency-Key", key)
                                .header("Content-Type", "application/json")
                                .POST(HttpRequest.BodyPublishers.ofString("{}"))
                                .build(),
                        HttpResponse.BodyHandlers.ofString())
                .get(10, java.util.concurrent.TimeUnit.SECONDS);
    }

    private void respond(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String operation = request.getParameter("operation");
        response.setContentType("text/plain;charset=UTF-8");
        response.setHeader("X-Lifecycle", "preserved");
        if (operation.startsWith("retain")) {
            response.setContentLength(BODY.length());
        }
        boolean writer = Boolean.parseBoolean(request.getParameter("writer"));
        if (writer) response.getWriter().write(BODY);
        else response.getOutputStream().write(BODY.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        if (Boolean.parseBoolean(request.getParameter("committed"))) response.flushBuffer();
        committedBeforeOperation.set(response.isCommitted());
        try {
            switch (operation) {
                case "error" -> response.sendError(400);
                case "errorMessage" -> response.sendError(500, "expected container error");
                case "redirect" -> response.sendRedirect("/destination");
                case "redirectStatus" -> response.sendRedirect("/destination", 307);
                case "redirectClear" -> response.sendRedirect("/destination", true);
                case "redirectAll" -> response.sendRedirect("/destination", 307, true);
                case "retain" -> response.sendRedirect("/destination", false);
                case "retainStatus" -> response.sendRedirect("/destination", 307, false);
                default -> throw new IllegalArgumentException(operation);
            }
            if (writer) response.getWriter().flush();
        } catch (IllegalStateException exception) {
            failure.set(exception);
        }
    }

    public static class Mutation {
        @IdempotentOperation("servlet-response-mutation")
        public void mutate() {}
    }
}
