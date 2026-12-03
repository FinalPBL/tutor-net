package com.tutornet.gateway;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.buffer.*;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.*;

class RequestBoundaryTest {
  private static MockServerWebExchange exchangeWithNoNativeServer(MockServerHttpRequest request) {
    // Only the native transport is absent; headers and streaming bodies stay real.
    var fixture = org.mockito.Mockito.spy(request);
    org.mockito.Mockito.doReturn(null).when(fixture).getNativeRequest();
    return MockServerWebExchange.from(fixture);
  }

  @Test
  void declaredOversizeBodyIsRejectedBeforeForwarding() {
    var exchange =
        exchangeWithNoNativeServer(
            MockServerHttpRequest.post("/api/v1/test")
                .header("Content-Length", "12000000")
                .body(""));
    new RequestBoundary()
        .filter(exchange, x -> Mono.error(new AssertionError("oversize request forwarded")))
        .block();
    assertEquals(413, exchange.getResponse().getStatusCode().value());
  }

  @Test
  void chunkedOversizeBodyCannotBypassLimit() {
    var buffers = new DefaultDataBufferFactory();
    var request =
        MockServerHttpRequest.post("/api/v1/test")
            .body(
                Flux.just(
                    buffers.wrap(new byte[6 * 1024 * 1024]),
                    buffers.wrap(new byte[6 * 1024 * 1024])));
    var exchange = exchangeWithNoNativeServer(request);
    var error =
        assertThrows(
            ResponseStatusException.class,
            () ->
                new RequestBoundary()
                    .filter(
                        exchange,
                        x -> x.getRequest().getBody().doOnNext(DataBufferUtils::release).then())
                    .block());
    assertEquals(413, error.getStatusCode().value());
  }

  @Test
  void malformedContextAndSpoofedForwardingAreSanitized() {
    var exchange =
        exchangeWithNoNativeServer(
            MockServerHttpRequest.get("/api/v1/test")
                .header("Forwarded", "for=untrusted")
                .header("X-Forwarded-Host", "evil.test")
                .header("traceparent", "invalid")
                .header("tracestate", "secret=unapproved")
                .header("X-Request-Id", "bad id")
                .header("X-Correlation-Id", "safe-id")
                .build());
    new RequestBoundary()
        .filter(
            exchange,
            x -> {
              var h = x.getRequest().getHeaders();
              for (String name :
                  new String[] {"Forwarded", "X-Forwarded-Host", "traceparent", "tracestate"})
                assertNull(h.getFirst(name));
              assertNotEquals("bad id", h.getFirst("X-Request-Id"));
              assertEquals("safe-id", h.getFirst("X-Correlation-Id"));
              return Mono.empty();
            })
        .block();
  }

  @Test
  void generatedProblemDetailsUseSafeAuthenticationChallengeContract() {
    for (var problem :
        List.of(new ProblemCase(401, "UNAUTHORIZED"), new ProblemCase(403, "FORBIDDEN"))) {
      var exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/v1/test").build());

      Problems.send(exchange, problem.status(), problem.code()).block();

      var response = exchange.getResponse();
      assertEquals(problem.status(), response.getStatusCode().value());
      assertTrue(
          response
              .getHeaders()
              .getFirst(HttpHeaders.CONTENT_TYPE)
              .contains("application/problem+json"));
      assertEquals("no-store", response.getHeaders().getFirst(HttpHeaders.CACHE_CONTROL));
      if (problem.status() == 401)
        assertEquals("Bearer", response.getHeaders().getFirst(HttpHeaders.WWW_AUTHENTICATE));
      else assertNull(response.getHeaders().getFirst(HttpHeaders.WWW_AUTHENTICATE));

      var body = response.getBodyAsString().block();
      assertNotNull(body);
      assertTrue(body.contains("\"status\":" + problem.status()));
      assertFalse(body.contains("Bearer "));
      assertFalse(body.contains("Exception"));
      assertFalse(body.contains("stackTrace"));
      assertFalse(body.contains("token"));
    }
  }

  private record ProblemCase(int status, String code) {}
}
