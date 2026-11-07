package com.tutornet.gateway;

import java.time.Duration;
import java.util.*;
import org.springframework.cloud.gateway.route.*;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import org.springframework.http.*;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.cors.*;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;
import reactor.core.publisher.Mono;

@Configuration(proxyBeanMethods = false)
class GatewayConfiguration {
  // Boot gates its default propagator on export; propagation must survive disabled export.
  @Bean
  io.opentelemetry.context.propagation.TextMapPropagator w3cPropagation() {
    return io.opentelemetry.api.trace.propagation.W3CTraceContextPropagator.getInstance();
  }

  @Bean
  RouteLocator routes(
      RouteLocatorBuilder builder,
      GatewaySettings settings,
      Environment env,
      RateLimitFilter limiter) {
    boolean localTest = Arrays.asList(env.getActiveProfiles()).contains("local-test");
    settings.validate(localTest);
    if (!localTest
        && !settings.routes().isEmpty()
        && (!env.getProperty("spring.data.redis.ssl.enabled", Boolean.class, false)
            || env.getProperty("spring.data.redis.host", "").isBlank()
            || env.getProperty("spring.data.redis.username", "").isBlank()
            || env.getProperty("spring.data.redis.password", "").isBlank()))
      throw new IllegalArgumentException(
          "Enabled routes require external Redis TLS and ACL credentials");
    var routes = builder.routes();
    for (var r : settings.routes())
      routes.route(
          r.id(),
          p ->
              p.path(r.path())
                  .and()
                  .method(r.methods().toArray(String[]::new))
                  .filters(
                      f ->
                          f.filter((x, chain) -> limiter.filter(x, chain, r))
                              .setRequestSize(11L * 1024 * 1024)
                              .removeRequestHeader(
                                  r.relayToken() ? "X-Gateway-Unused" : "Authorization"))
                  .uri(r.target()));
    return routes.build();
  }

  @Bean
  ReactiveJwtDecoder decoder(GatewaySettings settings) {
    if (settings.jwks() == null)
      return token -> Mono.error(new BadJwtException("No Identity contract enabled"));
    var webClient =
        org.springframework.web.reactive.function.client.WebClient.builder()
            .clientConnector(
                new org.springframework.http.client.reactive.ReactorClientHttpConnector(
                    reactor.netty.http.client.HttpClient.create()
                        .option(io.netty.channel.ChannelOption.CONNECT_TIMEOUT_MILLIS, 1000)
                        .responseTimeout(Duration.ofSeconds(2))))
            .build();
    var decoder =
        NimbusReactiveJwtDecoder.withJwkSetUri(settings.jwks())
            .webClient(webClient)
            .jwsAlgorithm(SignatureAlgorithm.RS256)
            .build();
    decoder.setJwtValidator(
        new DelegatingOAuth2TokenValidator<>(
            JwtValidators.createDefaultWithIssuer(settings.issuer()),
            jwt -> {
              boolean valid =
                  jwt.getAudience().contains(settings.audience())
                      && jwt.getSubject() != null
                      && jwt.getSubject().matches("[A-Za-z0-9:_@.-]{1,128}")
                      && jwt.getExpiresAt() != null;
              return valid
                  ? OAuth2TokenValidatorResult.success()
                  : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
            }));
    return decoder;
  }

  @Bean
  SecurityWebFilterChain security(
      ServerHttpSecurity http, GatewaySettings settings, ReactiveJwtDecoder decoder) {
    var cors = new CorsConfiguration();
    cors.setAllowedOrigins(settings.origins());
    cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "OPTIONS"));
    cors.setAllowedHeaders(
        List.of(
            "Authorization",
            "Content-Type",
            "X-Request-Id",
            "X-Correlation-Id",
            "traceparent",
            "tracestate"));
    cors.setExposedHeaders(
        List.of(
            "X-Request-Id",
            "X-Correlation-Id",
            "Retry-After",
            "X-Trace-Id",
            "X-RateLimit-Limit",
            "X-RateLimit-Remaining",
            "X-RateLimit-Reset"));
    cors.setAllowCredentials(false);
    cors.setMaxAge(600L);
    var source = new UrlBasedCorsConfigurationSource();
    source.registerCorsConfiguration("/api/**", cors);
    return http.csrf(c -> c.disable())
        .httpBasic(c -> c.disable())
        .formLogin(c -> c.disable())
        .securityContextRepository(
            org.springframework.security.web.server.context.NoOpServerSecurityContextRepository
                .getInstance())
        .requestCache(
            c ->
                c.requestCache(
                    org.springframework.security.web.server.savedrequest.NoOpServerRequestCache
                        .getInstance()))
        .cors(c -> c.configurationSource(source))
        .authorizeExchange(
            a ->
                a.pathMatchers("/actuator/health/liveness", "/actuator/health/readiness")
                    .permitAll()
                    .anyExchange()
                    .access(
                        (auth, ctx) -> {
                          var req = ctx.getExchange().getRequest();
                          var route =
                              settings.routes().stream()
                                  .filter(
                                      r ->
                                          r.methods().contains(req.getMethod().name())
                                              && new AntPathMatcher()
                                                  .match(r.path(), req.getPath().value()))
                                  .findFirst();
                          if (route.isEmpty()) return Mono.just(new AuthorizationDecision(false));
                          if (route.get().publicRoute())
                            return Mono.just(new AuthorizationDecision(true));
                          return auth.<org.springframework.security.authorization
                                      .AuthorizationResult>
                                  map(
                                      user ->
                                          new AuthorizationDecision(
                                              user.isAuthenticated()
                                                  && (route.get().scope() == null
                                                      || user.getAuthorities().stream()
                                                          .anyMatch(
                                                              g ->
                                                                  g.getAuthority()
                                                                      .equals(
                                                                          "SCOPE_"
                                                                              + route
                                                                                  .get()
                                                                                  .scope())))))
                              .defaultIfEmpty(new AuthorizationDecision(false));
                        }))
        .exceptionHandling(
            e ->
                e.authenticationEntryPoint((x, err) -> Problems.send(x, 401, "UNAUTHORIZED"))
                    .accessDeniedHandler((x, err) -> Problems.send(x, 403, "FORBIDDEN")))
        .oauth2ResourceServer(
            o ->
                o.jwt(j -> j.jwtDecoder(decoder))
                    .authenticationEntryPoint((x, err) -> Problems.send(x, 401, "UNAUTHORIZED")))
        .build();
  }
}
