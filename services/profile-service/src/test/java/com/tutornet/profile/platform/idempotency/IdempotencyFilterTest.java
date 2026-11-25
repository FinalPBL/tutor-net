package com.tutornet.profile.platform.idempotency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.tutornet.profile.platform.configuration.IdempotencyProperties;
import com.tutornet.profile.platform.security.CurrentActor;
import com.tutornet.profile.platform.security.CurrentActorProvider;
import com.tutornet.profile.platform.web.error.ApiProblemFactory;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerExecutionChain;
import org.springframework.web.servlet.HandlerMapping;

class IdempotencyFilterTest {
    private IdempotencyStore store;
    private IdempotencyFilter filter;
    private HandlerMapping mappings;

    @BeforeEach
    void setUp() {
        store = mock(IdempotencyStore.class);
        mappings = mock(HandlerMapping.class);
        CurrentActorProvider actorProvider = () -> new CurrentActor("actor-1", java.util.Set.of("ROLE_USER"), true);
        filter = new IdempotencyFilter(
                store,
                new IdempotencySupport(),
                actorProvider,
                new IdempotencyProperties(Duration.ofHours(1), 32, 32),
                new ApiProblemFactory(),
                tools.jackson.databind.json.JsonMapper.builder()
                        .findAndAddModules()
                        .build(),
                List.of(mappings));
    }

    @Test
    void bypassesUnannotatedEndpointEvenWhenKeyIsPresent() throws Exception {
        MockHttpServletRequest request = request("/unannotated", "{}", "key-1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        when(mappings.getHandler(request))
                .thenReturn(new HandlerExecutionChain(
                        new HandlerMethod(new TestController(), TestController.class.getMethod("unannotated"))));

        filter.doFilter(request, response, (req, res) -> res.getWriter().write("ok"));

        verify(store, never()).claim(any(), any(), any());
        assertThat(response.getContentAsString()).isEqualTo("ok");
    }

    @Test
    void usesOperationCallerAndRawBodyFingerprintForAnnotatedEndpoint() throws Exception {
        MockHttpServletRequest request = request("/annotated?x=1", "{\"value\":1}", "key-1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        setAnnotatedHandler(request);
        when(store.claim(any(), any(), any()))
                .thenReturn(new IdempotencyStore.Claim(IdempotencyStore.Status.ACQUIRED, null, null, null));

        filter.doFilter(request, response, (req, res) -> {
            assertThat(req.getInputStream().readAllBytes()).isEqualTo("{\"value\":1}".getBytes(StandardCharsets.UTF_8));
            ((jakarta.servlet.http.HttpServletResponse) res).setStatus(201);
            res.setContentType("text/plain");
            res.getWriter().write("created");
        });

        verify(store)
                .claim(
                        eq(new IdempotencyScope("create-thing", "actor:actor-1", new IdempotencyKey("key-1"))),
                        any(),
                        any());
        verify(store)
                .complete(
                        eq(new IdempotencyScope("create-thing", "actor:actor-1", new IdempotencyKey("key-1"))),
                        any(),
                        eq(201),
                        eq("text/plain"),
                        eq("created"));
        assertThat(response.getContentAsString()).isEqualTo("created");
    }

    @Test
    void excludesTransportSecurityAndObservabilityHeadersFromFingerprint() throws Exception {
        MockHttpServletRequest first = request("/annotated", "{\"value\":1}", "key-1");
        first.addHeader("Content-Length", "999");
        first.addHeader("Authorization", "Bearer token-one");
        first.addHeader("X-Request-Id", "request-one");
        first.addHeader("traceparent", "00-aaa-bbb-01");
        MockHttpServletRequest second = request("/annotated", "{\"value\":1}", "key-1");
        second.addHeader("Content-Length", "1");
        second.addHeader("Authorization", "Bearer token-two");
        second.addHeader("X-Request-Id", "request-two");
        second.addHeader("traceparent", "00-ccc-ddd-01");
        setAnnotatedHandler(first);
        setAnnotatedHandler(second);
        when(store.claim(any(), any(), any()))
                .thenReturn(new IdempotencyStore.Claim(IdempotencyStore.Status.ACQUIRED, null, null, null));

        filter.doFilter(first, new MockHttpServletResponse(), (req, res) -> {});
        filter.doFilter(second, new MockHttpServletResponse(), (req, res) -> {});

        org.mockito.ArgumentCaptor<String> fingerprints = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(store, org.mockito.Mockito.times(2)).claim(any(), fingerprints.capture(), any());
        assertThat(fingerprints.getAllValues()).containsOnly(fingerprints.getValue());
    }

    @Test
    void includesRelevantIfMatchPreconditionInFingerprint() throws Exception {
        MockHttpServletRequest first = request("/annotated", "{\"value\":1}", "key-1");
        MockHttpServletRequest second = request("/annotated", "{\"value\":1}", "key-1");
        first.addHeader("If-Match", "\"10\"");
        second.addHeader("If-Match", "\"11\"");
        setAnnotatedHandler(first);
        setAnnotatedHandler(second);
        when(store.claim(any(), any(), any()))
                .thenReturn(new IdempotencyStore.Claim(IdempotencyStore.Status.ACQUIRED, null, null, null));

        filter.doFilter(first, new MockHttpServletResponse(), (req, res) -> {});
        filter.doFilter(second, new MockHttpServletResponse(), (req, res) -> {});

        org.mockito.ArgumentCaptor<String> fingerprints = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(store, org.mockito.Mockito.times(2)).claim(any(), fingerprints.capture(), any());
        assertThat(fingerprints.getAllValues().get(0))
                .isNotEqualTo(fingerprints.getAllValues().get(1));
    }

    @Test
    void preservesExactRawBodyDifferencesInFingerprint() throws Exception {
        MockHttpServletRequest first = request("/annotated", "{\"a\":1,\"b\":2}", "key-1");
        MockHttpServletRequest second = request("/annotated", "{\"b\":2, \"a\":1}", "key-1");
        setAnnotatedHandler(first);
        setAnnotatedHandler(second);
        when(store.claim(any(), any(), any()))
                .thenReturn(new IdempotencyStore.Claim(IdempotencyStore.Status.ACQUIRED, null, null, null));

        filter.doFilter(first, new MockHttpServletResponse(), (req, res) -> {});
        filter.doFilter(second, new MockHttpServletResponse(), (req, res) -> {});

        org.mockito.ArgumentCaptor<String> fingerprints = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(store, org.mockito.Mockito.times(2)).claim(any(), fingerprints.capture(), any());
        assertThat(fingerprints.getAllValues().get(0))
                .isNotEqualTo(fingerprints.getAllValues().get(1));
    }

    @Test
    void usesSeparateScopesForDifferentOperationsWithSameCallerAndKey() throws Exception {
        MockHttpServletRequest first = request("/annotated", "{\"value\":1}", "key-1");
        MockHttpServletRequest second = request("/other", "{\"value\":1}", "key-1");
        setAnnotatedHandler(first);
        when(mappings.getHandler(second))
                .thenReturn(new HandlerExecutionChain(
                        new HandlerMethod(new TestController(), TestController.class.getMethod("otherOperation"))));
        when(store.claim(any(), any(), any()))
                .thenReturn(new IdempotencyStore.Claim(IdempotencyStore.Status.ACQUIRED, null, null, null));

        filter.doFilter(first, new MockHttpServletResponse(), (req, res) -> {});
        filter.doFilter(second, new MockHttpServletResponse(), (req, res) -> {});

        org.mockito.ArgumentCaptor<IdempotencyScope> scopes =
                org.mockito.ArgumentCaptor.forClass(IdempotencyScope.class);
        verify(store, org.mockito.Mockito.times(2)).claim(scopes.capture(), any(), any());
        assertThat(scopes.getAllValues())
                .extracting(IdempotencyScope::operation)
                .containsExactly("create-thing", "update-thing");
    }

    @Test
    void replaysStoredStatusBodyAndContentType() throws Exception {
        MockHttpServletRequest request = request("/annotated", "{}", "key-1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        setAnnotatedHandler(request);
        when(store.claim(any(), any(), any()))
                .thenReturn(new IdempotencyStore.Claim(IdempotencyStore.Status.REPLAY, 202, "text/plain", "replayed"));

        filter.doFilter(request, response, mock(FilterChain.class));

        assertThat(response.getStatus()).isEqualTo(202);
        assertThat(response.getContentType()).isEqualTo("text/plain");
        assertThat(response.getContentAsString()).isEqualTo("replayed");
    }

    @Test
    void returnsConflictProblemForSameScopeKeyDifferentFingerprint() throws Exception {
        MockHttpServletRequest request = request("/annotated", "{}", "key-1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        setAnnotatedHandler(request);
        when(store.claim(any(), any(), any()))
                .thenReturn(new IdempotencyStore.Claim(IdempotencyStore.Status.CONFLICT, null, null, null));

        filter.doFilter(request, response, mock(FilterChain.class));

        assertThat(response.getStatus()).isEqualTo(409);
        assertThat(response.getContentType()).startsWith("application/problem+json");
        assertThat(response.getContentAsString()).contains("IDEMPOTENCY_CONFLICT");
    }

    @Test
    void bypassesMultipartRequests() throws Exception {
        MockHttpServletRequest request = request("/annotated", "{}", "key-1");
        request.setContentType("multipart/form-data; boundary=x");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> res.getWriter().write("ok"));

        verify(store, never()).claim(any(), any(), any());
        assertThat(response.getContentAsString()).isEqualTo("ok");
    }

    @Test
    void rejectsOversizeAnnotatedBodyWithProblemDetail() throws Exception {
        MockHttpServletRequest request = request("/annotated", "x".repeat(33), "key-1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        setAnnotatedHandler(request);

        filter.doFilter(request, response, mock(FilterChain.class));

        verify(store, never()).claim(any(), any(), any());
        assertThat(response.getStatus()).isEqualTo(413);
        assertThat(response.getContentAsString()).contains("IDEMPOTENCY_BODY_TOO_LARGE");
    }

    @Test
    void rejectsUnauthenticatedCallerWith401Unauthorized() throws Exception {
        CurrentActorProvider unauthProvider = () -> new CurrentActor(null, java.util.Set.of(), false);
        IdempotencyFilter unauthFilter = new IdempotencyFilter(
                store,
                new IdempotencySupport(),
                unauthProvider,
                new IdempotencyProperties(Duration.ofHours(1), 32, 32),
                new ApiProblemFactory(),
                tools.jackson.databind.json.JsonMapper.builder()
                        .findAndAddModules()
                        .build(),
                List.of(mappings));

        MockHttpServletRequest request = request("/annotated", "{}", "key-1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        setAnnotatedHandler(request);

        unauthFilter.doFilter(request, response, mock(FilterChain.class));

        verify(store, never()).claim(any(), any(), any());
        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentType()).startsWith("application/problem+json");
        assertThat(response.getContentAsString()).contains("UNAUTHENTICATED_IDEMPOTENT_OPERATION");
    }

    @Test
    void deliversOversizedServletOutputStreamResponseAndDoesNotStoreReplay() throws Exception {
        MockHttpServletRequest request = request("/annotated", "{}", "key-1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        String body = "x".repeat(100);
        setAnnotatedHandler(request);
        when(store.claim(any(), any(), any()))
                .thenReturn(new IdempotencyStore.Claim(IdempotencyStore.Status.ACQUIRED, null, null, null));

        filter.doFilter(request, response, (req, res) -> {
            jakarta.servlet.http.HttpServletResponse servletResponse = (jakarta.servlet.http.HttpServletResponse) res;
            servletResponse.setStatus(201);
            res.setContentType("text/plain");
            servletResponse.setHeader("X-Response-Test", "preserved");
            res.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));
        });

        verify(store, never()).complete(any(), any(), any(Integer.class), any(), any());
        assertThat(response.getStatus()).isEqualTo(201);
        assertThat(response.getHeader("X-Response-Test")).isEqualTo("preserved");
        assertThat(response.getContentAsString()).isEqualTo(body);
    }

    @Test
    void deliversOversizedPrintWriterResponseAndDoesNotStoreReplay() throws Exception {
        MockHttpServletRequest request = request("/annotated", "{}", "key-1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        String body = "y".repeat(100);
        setAnnotatedHandler(request);
        when(store.claim(any(), any(), any()))
                .thenReturn(new IdempotencyStore.Claim(IdempotencyStore.Status.ACQUIRED, null, null, null));

        filter.doFilter(request, response, (req, res) -> {
            jakarta.servlet.http.HttpServletResponse servletResponse = (jakarta.servlet.http.HttpServletResponse) res;
            servletResponse.setStatus(202);
            res.setContentType("text/plain");
            servletResponse.setHeader("X-Response-Test", "preserved");
            res.getWriter().write(body);
        });

        verify(store, never()).complete(any(), any(), any(Integer.class), any(), any());
        assertThat(response.getStatus()).isEqualTo(202);
        assertThat(response.getHeader("X-Response-Test")).isEqualTo("preserved");
        assertThat(response.getContentAsString()).isEqualTo(body);
    }

    @Test
    void completesBoundedResponseBeforeClientDisconnectAndReplaysIt() throws Exception {
        MockHttpServletRequest first = request("/annotated", "{}", "key-1");
        setAnnotatedHandler(first);
        AtomicBoolean completed = new AtomicBoolean();
        AtomicBoolean deliveryBeforeCompletion = new AtomicBoolean();
        AtomicReference<IdempotencyStore.Claim> stored = new AtomicReference<>();
        when(store.claim(any(), any(), any()))
                .thenAnswer(invocation -> stored.get() == null
                        ? new IdempotencyStore.Claim(IdempotencyStore.Status.ACQUIRED, null, null, null)
                        : stored.get());
        org.mockito.Mockito.doAnswer(invocation -> {
                    completed.set(true);
                    stored.set(new IdempotencyStore.Claim(
                            IdempotencyStore.Status.REPLAY,
                            invocation.getArgument(2, Integer.class),
                            invocation.getArgument(3, String.class),
                            invocation.getArgument(4, String.class)));
                    return true;
                })
                .when(store)
                .complete(any(), any(), any(Integer.class), any(), any());

        MockHttpServletResponse disconnectedResponse = new MockHttpServletResponse() {
            private final ServletOutputStream disconnected = new ServletOutputStream() {
                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setWriteListener(WriteListener writeListener) {}

                @Override
                public void write(int value) throws IOException {
                    deliveryBeforeCompletion.set(!completed.get());
                    throw new IOException("client disconnected");
                }
            };

            @Override
            public ServletOutputStream getOutputStream() {
                return disconnected;
            }
        };

        assertThatThrownBy(() -> filter.doFilter(first, disconnectedResponse, (req, res) -> {
                    ((jakarta.servlet.http.HttpServletResponse) res).setStatus(201);
                    res.setContentType("text/plain");
                    res.getOutputStream().write("created".getBytes(StandardCharsets.UTF_8));
                }))
                .isInstanceOf(IOException.class)
                .hasMessage("client disconnected");
        assertThat(deliveryBeforeCompletion).isFalse();
        assertThat(completed).isTrue();

        MockHttpServletRequest retry = request("/annotated", "{}", "key-1");
        setAnnotatedHandler(retry);
        MockHttpServletResponse replay = new MockHttpServletResponse();

        filter.doFilter(retry, replay, mock(FilterChain.class));

        assertThat(replay.getStatus()).isEqualTo(201);
        assertThat(replay.getContentType()).isEqualTo("text/plain");
        assertThat(replay.getContentAsString()).isEqualTo("created");
    }

    @Test
    void storesResponseAtExactConfiguredLimit() throws Exception {
        MockHttpServletRequest request = request("/annotated", "{}", "key-1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        String body = "x".repeat(32);
        setAnnotatedHandler(request);
        when(store.claim(any(), any(), any()))
                .thenReturn(new IdempotencyStore.Claim(IdempotencyStore.Status.ACQUIRED, null, null, null));

        filter.doFilter(
                request, response, (req, res) -> res.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8)));

        verify(store).complete(any(), any(), eq(200), any(), eq(body));
        assertThat(response.getContentAsString()).isEqualTo(body);
    }

    @Test
    void springJacksonConverterFlushRemainsReplayable() throws Exception {
        MockHttpServletRequest request = request("/annotated", "{}", "key-1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        setAnnotatedHandler(request);
        when(store.claim(any(), any(), any()))
                .thenReturn(new IdempotencyStore.Claim(IdempotencyStore.Status.ACQUIRED, null, null, null));
        var converter = new org.springframework.http.converter.json.JacksonJsonHttpMessageConverter(
                tools.jackson.databind.json.JsonMapper.builder()
                        .enable(tools.jackson.core.StreamWriteFeature.FLUSH_PASSED_TO_STREAM)
                        .build());

        filter.doFilter(
                request,
                response,
                (req, res) -> converter.write(
                        java.util.Map.of("ok", true),
                        org.springframework.http.MediaType.APPLICATION_JSON,
                        new org.springframework.http.HttpOutputMessage() {
                            private final org.springframework.http.HttpHeaders headers =
                                    new org.springframework.http.HttpHeaders();

                            @Override
                            public java.io.OutputStream getBody() throws IOException {
                                return res.getOutputStream();
                            }

                            @Override
                            public org.springframework.http.HttpHeaders getHeaders() {
                                return headers;
                            }
                        }));

        verify(store).complete(any(), any(), eq(200), any(), eq("{\"ok\":true}"));
        assertThat(response.getContentAsString()).isEqualTo("{\"ok\":true}");
    }

    @Test
    void deliversResponseOneByteOverLimitWithoutStoringReplay() throws Exception {
        MockHttpServletRequest request = request("/annotated", "{}", "key-1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        String body = "x".repeat(33);
        setAnnotatedHandler(request);
        when(store.claim(any(), any(), any()))
                .thenReturn(new IdempotencyStore.Claim(IdempotencyStore.Status.ACQUIRED, null, null, null));

        filter.doFilter(
                request, response, (req, res) -> res.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8)));

        verify(store, never()).complete(any(), any(), any(Integer.class), any(), any());
        assertThat(response.getContentAsString()).isEqualTo(body);
    }

    @Test
    void explicitlyCommittedResponseStreamsWithoutStoringReplay() throws Exception {
        MockHttpServletRequest request = request("/annotated", "{}", "key-1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        setAnnotatedHandler(request);
        when(store.claim(any(), any(), any()))
                .thenReturn(new IdempotencyStore.Claim(IdempotencyStore.Status.ACQUIRED, null, null, null));

        filter.doFilter(request, response, (req, res) -> {
            res.getOutputStream().write("streamed".getBytes(StandardCharsets.UTF_8));
            ((jakarta.servlet.http.HttpServletResponse) res).flushBuffer();
        });

        verify(store, never()).complete(any(), any(), any(Integer.class), any(), any());
        assertThat(response.getContentAsString()).isEqualTo("streamed");
    }

    @Test
    void repeatedGetWriterReturnsSameAccessorAndPreservesBody() throws Exception {
        MockHttpServletRequest request = request("/annotated", "{}", "key-1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        setAnnotatedHandler(request);
        when(store.claim(any(), any(), any()))
                .thenReturn(new IdempotencyStore.Claim(IdempotencyStore.Status.ACQUIRED, null, null, null));

        filter.doFilter(request, response, (req, res) -> {
            java.io.PrintWriter first = res.getWriter();
            java.io.PrintWriter second = res.getWriter();
            assertThat(second).isSameAs(first);
            first.write("a");
            second.write("b");
        });

        verify(store).complete(any(), any(), eq(200), any(), eq("ab"));
        assertThat(response.getContentAsString()).isEqualTo("ab");
    }

    @Test
    void mixingWriterAndOutputStreamFollowsServletApiRules() throws Exception {
        MockHttpServletRequest writerFirst = request("/annotated", "{}", "writer-first");
        setAnnotatedHandler(writerFirst);
        when(store.claim(any(), any(), any()))
                .thenReturn(new IdempotencyStore.Claim(IdempotencyStore.Status.ACQUIRED, null, null, null));

        assertThatThrownBy(() -> filter.doFilter(writerFirst, new MockHttpServletResponse(), (req, res) -> {
                    res.getWriter();
                    res.getOutputStream();
                }))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("getWriter() has already been called");

        MockHttpServletRequest streamFirst = request("/annotated", "{}", "stream-first");
        setAnnotatedHandler(streamFirst);
        assertThatThrownBy(() -> filter.doFilter(streamFirst, new MockHttpServletResponse(), (req, res) -> {
                    res.getOutputStream();
                    res.getWriter();
                }))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("getOutputStream() has already been called");
    }

    @Test
    void asynchronousResponseIsDeliveredWithoutStoringReplay() throws Exception {
        MockHttpServletRequest request = request("/annotated", "{}", "key-1");
        request.setAsyncSupported(true);
        MockHttpServletResponse response = new MockHttpServletResponse();
        setAnnotatedHandler(request);
        when(store.claim(any(), any(), any()))
                .thenReturn(new IdempotencyStore.Claim(IdempotencyStore.Status.ACQUIRED, null, null, null));

        filter.doFilter(request, response, (req, res) -> {
            req.startAsync(req, res);
            res.getWriter().write("async");
        });

        verify(store, never()).complete(any(), any(), any(Integer.class), any(), any());
        assertThat(response.getContentAsString()).isEqualTo("async");
    }

    @Test
    void propagatesApplicationFailureWithoutCompletingReplay() throws Exception {
        MockHttpServletRequest request = request("/annotated", "{}", "key-1");
        setAnnotatedHandler(request);
        when(store.claim(any(), any(), any()))
                .thenReturn(new IdempotencyStore.Claim(IdempotencyStore.Status.ACQUIRED, null, null, null));
        IllegalStateException failure = new IllegalStateException("application failed");

        assertThatThrownBy(() -> filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> {
                    throw failure;
                }))
                .isSameAs(failure);

        verify(store, never()).complete(any(), any(), any(Integer.class), any(), any());
    }

    private void setAnnotatedHandler(MockHttpServletRequest request) throws NoSuchMethodException, Exception {
        when(mappings.getHandler(request))
                .thenReturn(new HandlerExecutionChain(
                        new HandlerMethod(new TestController(), TestController.class.getMethod("annotated"))));
    }

    private MockHttpServletRequest request(String path, String body, String key) {
        int queryIndex = path.indexOf('?');
        MockHttpServletRequest request =
                new MockHttpServletRequest("POST", queryIndex < 0 ? path : path.substring(0, queryIndex));
        if (queryIndex >= 0) {
            request.setQueryString(path.substring(queryIndex + 1));
        }
        request.setContentType("application/json; charset=UTF-8");
        request.addHeader("Idempotency-Key", key);
        request.setContent(body.getBytes(StandardCharsets.UTF_8));
        return request;
    }

    static class TestController {
        @IdempotentOperation("create-thing")
        public void annotated() {}

        @IdempotentOperation("update-thing")
        public void otherOperation() {}

        public void unannotated() {}
    }
}
