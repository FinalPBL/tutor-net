package com.tutornet.gateway;

import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.*;
import org.springframework.http.*;
import org.springframework.http.server.reactive.*;
import org.springframework.stereotype.Component;
import org.springframework.web.server.*;
import reactor.core.publisher.*;

@Component
class RequestBoundary implements WebFilter, Ordered {
  public int getOrder() {
    return -200;
  }

  public Mono<Void> filter(ServerWebExchange x, WebFilterChain chain) {
    var original = x.getRequest();
    Object nativeRequest = ServerHttpRequestDecorator.getNativeRequest(original);
    if (nativeRequest instanceof reactor.netty.http.server.HttpServerRequest request
        && !request.uri().startsWith("/")) return Problems.send(x, 400, "INVALID_TARGET");
    if (original.getURI().isAbsolute() && original.getURI().getRawUserInfo() != null)
      return Problems.send(x, 400, "INVALID_TARGET");
    String requestId = id(original.getHeaders().getFirst("X-Request-Id"));
    String correlation = id(original.getHeaders().getFirst("X-Correlation-Id"));
    String traceId =
        org.springframework.http.server.reactive.observation.ServerRequestObservationContext
            .findCurrent(x.getAttributes())
            .<io.micrometer.tracing.handler.TracingObservationHandler.TracingContext>map(
                c ->
                    c.get(
                        io.micrometer.tracing.handler.TracingObservationHandler.TracingContext
                            .class))
            .map(io.micrometer.tracing.handler.TracingObservationHandler.TracingContext::getSpan)
            .map(s -> s.context().traceId())
            .orElse("");
    var sanitized =
        original
            .mutate()
            .headers(
                h -> {
                  new ArrayList<>(h.headerNames())
                      .stream()
                          .filter(
                              n ->
                                  n.equalsIgnoreCase("Forwarded")
                                      || n.toLowerCase(Locale.ROOT).startsWith("x-forwarded-")
                                      || n.equalsIgnoreCase("X-Real-IP")
                                      || n.equalsIgnoreCase("baggage")
                                      || n.toLowerCase(Locale.ROOT).startsWith("x-user-"))
                          .forEach(h::remove);
                  h.set("X-Request-Id", requestId);
                  h.set("X-Correlation-Id", correlation);
                  String trace = h.getFirst("traceparent");
                  if (trace != null
                      && (!trace.matches("00-[a-f0-9]{32}-[a-f0-9]{16}-0[01]")
                          || trace.substring(3, 35).equals("0".repeat(32))
                          || trace.substring(36, 52).equals("0".repeat(16)))) {
                    h.remove("traceparent");
                    h.remove("tracestate");
                  }
                  // Remove raw state; the W3C propagator regenerates validated tracestate.
                  h.remove("tracestate");
                })
            .build();
    x.getResponse().getHeaders().set("X-Request-Id", requestId);
    x.getResponse().getHeaders().set("X-Correlation-Id", correlation);
    if (!traceId.isEmpty()) x.getResponse().getHeaders().set("X-Trace-Id", traceId);
    if (original.getHeaders().getContentLength() > 11 * 1024 * 1024)
      return Problems.send(x, 413, "PAYLOAD_TOO_LARGE");
    if (original.getHeaders().getUpgrade() != null
        || original.getHeaders().getAccept().contains(MediaType.TEXT_EVENT_STREAM))
      return Problems.send(x, 400, "STREAM_ROUTE_NOT_ENABLED");
    var bytes = new AtomicLong();
    var bounded =
        new ServerHttpRequestDecorator(sanitized) {
          public Flux<DataBuffer> getBody() {
            return super.getBody()
                .handle(
                    (buffer, sink) -> {
                      if (bytes.addAndGet(buffer.readableByteCount()) > 11 * 1024 * 1024) {
                        DataBufferUtils.release(buffer);
                        sink.error(new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE));
                      } else sink.next(buffer);
                    });
          }
        };
    long start = System.nanoTime();
    return chain
        .filter(x.mutate().request(bounded).build())
        .doFinally(
            signal ->
                LoggerFactory.getLogger(RequestBoundary.class)
                    .atInfo()
                    .addKeyValue("requestId", requestId)
                    .addKeyValue("correlationId", correlation)
                    .addKeyValue("traceId", traceId)
                    .addKeyValue(
                        "routeId",
                        Optional.ofNullable(
                                (org.springframework.cloud.gateway.route.Route)
                                    x.getAttribute(
                                        org.springframework.cloud.gateway.support
                                            .ServerWebExchangeUtils.GATEWAY_ROUTE_ATTR))
                            .map(org.springframework.cloud.gateway.route.Route::getId)
                            .orElse("unmatched"))
                    .addKeyValue("status", x.getResponse().getStatusCode())
                    .addKeyValue("durationMs", (System.nanoTime() - start) / 1000000)
                    .log("gateway_request"));
  }

  private static String id(String input) {
    return input != null && input.matches("[A-Za-z0-9._-]{1,64}")
        ? input
        : UUID.randomUUID().toString();
  }
}
