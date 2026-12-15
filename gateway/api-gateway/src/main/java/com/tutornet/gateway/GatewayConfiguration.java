package com.tutornet.gateway;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import java.io.File;
import java.io.IOException;
import java.security.interfaces.RSAPublicKey;
import java.text.ParseException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import org.springframework.cloud.gateway.route.*;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.cloud.gateway.support.RouteMetadataUtils;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import org.springframework.http.*;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.*;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.cors.*;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;
import reactor.core.publisher.Mono;

@Configuration(proxyBeanMethods = false)
class GatewayConfiguration {
  // Match Identity and Profile: timestamp validation is strict and uses zero clock skew.
  static final Duration JWT_CLOCK_SKEW = Duration.ZERO;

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
        && settings.routes().stream().anyMatch(r -> Boolean.TRUE.equals(r.enabled()))
        && (!env.getProperty("spring.data.redis.ssl.enabled", Boolean.class, false)
            || env.getProperty("spring.data.redis.host", "").isBlank()
            || env.getProperty("spring.data.redis.username", "").isBlank()
            || env.getProperty("spring.data.redis.password", "").isBlank()))
      throw new IllegalArgumentException(
          "Enabled routes require external Redis TLS and ACL credentials");
    var routes = builder.routes();
    for (var r : settings.routes()) {
      if (!Boolean.TRUE.equals(r.enabled())) continue;
      routes.route(
          r.id(),
          p -> {
            return p.path(r.path())
                .and()
                .method(r.methods().toArray(String[]::new))
                .filters(
                    f -> {
                      var configured =
                          f.filter((x, chain) -> limiter.filter(x, chain, r))
                              .setRequestSize(r.maxBodyBytes())
                              .filter((x, chain) -> relayOrStrip(x, chain, r));
                      return Boolean.TRUE.equals(r.noStore())
                          ? configured.setResponseHeader("Cache-Control", "no-store")
                          : configured;
                    })
                .metadata(
                    RouteMetadataUtils.RESPONSE_TIMEOUT_ATTR,
                    Math.toIntExact(r.responseTimeoutMs()))
                .uri(r.target());
          });
    }
    return routes.build();
  }

  @Bean
  ReactiveJwtDecoder decoder(GatewaySettings settings) {
    if (settings.jwks() == null && settings.jwksFile() == null)
      return token -> Mono.error(new BadJwtException("No Identity contract enabled"));
    if (settings.jwksFile() != null) {
      var decoder =
          NimbusReactiveJwtDecoder.withPublicKey(loadPinnedPublicKey(settings.jwksFile())).build();
      decoder.setJwtValidator(jwtValidator(settings, Clock.systemUTC()));
      return decoder;
    }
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
            .validateType(false)
            .jwtProcessorCustomizer(
                processor -> processor.setJWSTypeVerifier((type, context) -> {}))
            .jwsAlgorithm(SignatureAlgorithm.RS256)
            .build();
    decoder.setJwtValidator(jwtValidator(settings, Clock.systemUTC()));
    return decoder;
  }

  private static RSAPublicKey loadPinnedPublicKey(String configuredPath) {
    try {
      JWKSet set = JWKSet.load(new File(configuredPath));
      if (set.getKeys().size() != 1)
        throw new IllegalArgumentException("Pinned JWKS must contain exactly one public key");
      JWK jwk = set.getKeys().getFirst();
      if (!(jwk instanceof RSAKey rsa)
          || rsa.isPrivate()
          || rsa.getKeyUse() != null && !rsa.getKeyUse().equals(KeyUse.SIGNATURE))
        throw new IllegalArgumentException("Pinned JWKS must contain one public RSA signing key");
      RSAPublicKey key = rsa.toRSAPublicKey();
      if (key.getModulus().bitLength() < 2048)
        throw new IllegalArgumentException("Pinned RSA signing key must be at least 2048 bits");
      return key;
    } catch (IOException | ParseException | JOSEException | RuntimeException failure) {
      throw new IllegalArgumentException("Unable to load pinned Identity JWKS", failure);
    }
  }

  static OAuth2TokenValidator<Jwt> jwtValidator(GatewaySettings settings, Clock clock) {
    var timestampValidator = new JwtTimestampValidator(JWT_CLOCK_SKEW);
    timestampValidator.setClock(clock);
    timestampValidator.setAllowEmptyExpiryClaim(false);
    timestampValidator.setAllowEmptyNotBeforeClaim(false);
    return new DelegatingOAuth2TokenValidator<>(
        timestampValidator,
        new JwtIssuerValidator(settings.issuer()),
        jwt -> {
          boolean valid;
          try {
            var roles = jwt.getClaimAsStringList("roles");
            var rawRoles = jwt.getClaim("roles");
            Instant now = clock.instant();
            valid =
                "at+jwt".equals(jwt.getHeaders().get("typ"))
                    && jwt.getAudience().contains(settings.audience())
                    && jwt.getSubject() != null
                    && isUuid(jwt.getSubject())
                    && isUuid(jwt.getClaimAsString("sid"))
                    && jwt.getClaim("auth_version") instanceof Number n
                    && n.longValue() > 0
                    && jwt.getExpiresAt() != null
                    && jwt.getIssuedAt() != null
                    && !jwt.getIssuedAt().isAfter(now.plus(JWT_CLOCK_SKEW))
                    && jwt.getNotBefore() != null
                    && rawRoles instanceof List<?> rawRoleList
                    && rawRoleList.stream().allMatch(String.class::isInstance)
                    && roles != null
                    && !roles.isEmpty()
                    && roles.stream()
                        .allMatch(role -> role != null && role.matches("[A-Z][A-Z0-9_]{0,63}"));
          } catch (RuntimeException malformedClaim) {
            valid = false;
          }
          return valid
              ? OAuth2TokenValidatorResult.success()
              : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
        });
  }

  private static boolean isUuid(String value) {
    try {
      java.util.UUID.fromString(value);
      return value != null;
    } catch (RuntimeException e) {
      return false;
    }
  }

  static Mono<Void> relayOrStrip(
      org.springframework.web.server.ServerWebExchange exchange,
      org.springframework.cloud.gateway.filter.GatewayFilterChain chain,
      GatewaySettings.Route route) {
    if (!route.relayToken()) {
      var request =
          exchange
              .getRequest()
              .mutate()
              .headers(headers -> headers.remove(HttpHeaders.AUTHORIZATION))
              .build();
      return chain.filter(exchange.mutate().request(request).build());
    }
    return exchange
        .getPrincipal()
        .ofType(JwtAuthenticationToken.class)
        .flatMap(
            principal -> {
              var request =
                  exchange
                      .getRequest()
                      .mutate()
                      .headers(
                          headers ->
                              headers.set(
                                  HttpHeaders.AUTHORIZATION,
                                  "Bearer " + principal.getToken().getTokenValue()))
                      .build();
              return chain
                  .filter(exchange.mutate().request(request).build())
                  .thenReturn(Boolean.TRUE);
            })
        .switchIfEmpty(
            Mono.defer(
                () -> Problems.send(exchange, 401, "UNAUTHORIZED").thenReturn(Boolean.FALSE)))
        .then();
  }

  @Bean
  org.springframework.core.convert.converter.Converter<Jwt, Mono<AbstractAuthenticationToken>>
      jwtAuthenticationConverter() {
    var converter = new JwtAuthenticationConverter();
    converter.setJwtGrantedAuthoritiesConverter(
        jwt -> {
          var authorities = new ArrayList<org.springframework.security.core.GrantedAuthority>();
          Optional.ofNullable(jwt.getClaimAsStringList("roles"))
              .orElseGet(List::of)
              .stream()
              .filter(role -> role != null && role.matches("[A-Z][A-Z0-9_]{0,63}"))
              .map(
                  role ->
                      new org.springframework.security.core.authority.SimpleGrantedAuthority(
                          "ROLE_" + role))
              .forEach(authorities::add);
          String scopeClaim = jwt.getClaimAsString("scope");
          if (scopeClaim != null && !scopeClaim.isBlank())
            Arrays.stream(scopeClaim.strip().split(" +"))
                .filter(scope -> scope.matches("[A-Za-z][A-Za-z0-9._:-]{0,127}"))
                .map(
                    scope ->
                        new org.springframework.security.core.authority.SimpleGrantedAuthority(
                            "SCOPE_" + scope))
                .forEach(authorities::add);
          return authorities;
        });
    return new ReactiveJwtAuthenticationConverterAdapter(converter);
  }

  static boolean isAuthorized(
      org.springframework.security.core.Authentication user, GatewaySettings.Route route) {
    return route.publicRoute()
        || user != null
            && user.isAuthenticated()
            && hasAuthority(user, "ROLE_", route.role())
            && hasAuthority(user, "SCOPE_", route.scope());
  }

  private static boolean hasAuthority(
      org.springframework.security.core.Authentication user, String prefix, String required) {
    return required == null
        || user.getAuthorities().stream()
            .anyMatch(authority -> authority.getAuthority().equals(prefix + required));
  }

  @Bean
  SecurityWebFilterChain security(
      ServerHttpSecurity http, GatewaySettings settings, ReactiveJwtDecoder decoder) {
    var source = corsSource(settings);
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
                                          Boolean.TRUE.equals(r.enabled())
                                              && r.methods().contains(req.getMethod().name())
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
                                              isAuthorized(user, route.get()))
                                  )
                              .defaultIfEmpty(new AuthorizationDecision(false));
                        }))
        .exceptionHandling(
            e ->
                e.authenticationEntryPoint((x, err) -> Problems.send(x, 401, "UNAUTHORIZED"))
                    .accessDeniedHandler((x, err) -> Problems.send(x, 403, "FORBIDDEN")))
        .oauth2ResourceServer(
            o ->
                o.jwt(
                        j ->
                            j.jwtDecoder(decoder)
                                .jwtAuthenticationConverter(jwtAuthenticationConverter()))
                    .authenticationEntryPoint((x, err) -> Problems.send(x, 401, "UNAUTHORIZED")))
        .build();
  }

  UrlBasedCorsConfigurationSource corsSource(GatewaySettings settings) {
    var source = new UrlBasedCorsConfigurationSource();
    for (var route : settings.routes()) {
      var cors = new CorsConfiguration();
      cors.setAllowedOrigins(settings.origins());
      cors.setAllowedMethods(route.methods());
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
              "X-RateLimit-Reset",
              "X-Page",
              "X-Size",
              "X-Has-Next"));
      cors.setAllowCredentials(false);
      cors.setMaxAge(600L);
      source.registerCorsConfiguration(route.path(), cors);
    }
    return source;
  }
}
