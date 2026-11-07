package com.tutornet.gateway;

import io.micrometer.core.instrument.MeterRegistry;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.cloud.gateway.filter.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Component
class RateLimitFilter {
  private final SlidingWindowLimiter limiter;
  private final GatewaySettings settings;
  private final MeterRegistry metrics;

  RateLimitFilter(SlidingWindowLimiter limiter, GatewaySettings settings, MeterRegistry metrics) {
    this.limiter = limiter;
    this.settings = settings;
    this.metrics = metrics;
  }

  Mono<Void> filter(ServerWebExchange x, GatewayFilterChain chain, GatewaySettings.Route r) {
    Mono<String> identity =
        x.getPrincipal()
            .ofType(JwtAuthenticationToken.class)
            .map(p -> "actor:" + p.getToken().getIssuer() + ":" + p.getToken().getSubject())
            .defaultIfEmpty(
                "peer:"
                    + (x.getRequest().getRemoteAddress() == null
                        ? "unknown"
                        : x.getRequest().getRemoteAddress().getAddress().getHostAddress()));
    return identity
        .flatMap(
            actor ->
                limiter
                    .check(key(r.id(), actor), r.limit(), r.windowMs())
                    .map(d -> new Outcome(d, false))
                    .onErrorReturn(new Outcome(null, true)))
        .flatMap(
            outcome -> {
              String decision =
                  outcome.failed()
                      ? "dependency_unavailable"
                      : outcome.value().allowed() ? "allowed" : "rejected";
              metrics
                  .counter("gateway.rate.limit", "route", r.id(), "decision", decision)
                  .increment();
              if (outcome.failed()) return Problems.send(x, 503, "RATE_LIMIT_UNAVAILABLE");
              var d = outcome.value();
              var h = x.getResponse().getHeaders();
              h.set("X-RateLimit-Limit", Integer.toString(r.limit()));
              h.set("X-RateLimit-Remaining", Long.toString(d.remaining()));
              h.set("X-RateLimit-Reset", Long.toString(d.reset()));
              if (!d.allowed()) {
                h.set("Retry-After", Long.toString(d.retryAfter()));
                return Problems.send(x, 429, "TOO_MANY_REQUESTS");
              }
              return chain.filter(x);
            });
  }

  private record Outcome(SlidingWindowLimiter.Decision value, boolean failed) {}

  private String key(String route, String actor) {
    try {
      var mac = Mac.getInstance("HmacSHA256");
      mac.init(
          new SecretKeySpec(settings.keySecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      return "rl:v1:"
          + route
          + ":"
          + HexFormat.of().formatHex(mac.doFinal(actor.getBytes(StandardCharsets.UTF_8)));
    } catch (java.security.GeneralSecurityException e) {
      throw new IllegalStateException("HMAC unavailable", e);
    }
  }
}
