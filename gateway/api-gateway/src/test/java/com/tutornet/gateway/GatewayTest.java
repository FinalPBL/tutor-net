package com.tutornet.gateway;

import static org.junit.jupiter.api.Assertions.*;

import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.*;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.*;
import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.*;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.testcontainers.containers.GenericContainer;
import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;

class GatewayTest {
  @Test
  void absoluteFormProxyRequestsAreRejected() throws Exception {
    try (var socket = new java.net.Socket("127.0.0.1", port)) {
      socket.setSoTimeout(3000);
      var request =
          "GET http://untrusted.invalid/api/test HTTP/1.1\r\nHost: untrusted.invalid\r\nAuthorization: Bearer "
              + token("absolute-form", "gateway-test")
              + "\r\nConnection: close\r\n\r\n";
      socket.getOutputStream().write(request.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
      var status =
          new java.io.BufferedReader(new java.io.InputStreamReader(socket.getInputStream()))
              .readLine();
      assertTrue(status.contains("400"), status);
    }
  }

  @Test
  void w3cParentAndBoundedCorrelationReachBackend() throws Exception {
    String trace = "00-0123456789abcdef0123456789abcdef-0123456789abcdef-01";
    var r =
        get(
            "/api/test",
            token("traces", "gateway-test"),
            "traceparent",
            trace,
            "X-Correlation-Id",
            "x".repeat(100));
    assertEquals(200, r.statusCode());
    assertTrue(
        r.headers()
            .firstValue("X-Seen-Traceparent")
            .orElseThrow()
            .contains("0123456789abcdef0123456789abcdef"));
    assertEquals(
        "0123456789abcdef0123456789abcdef", r.headers().firstValue("X-Trace-Id").orElse("absent"));
    assertTrue(r.headers().firstValue("X-Correlation-Id").orElseThrow().length() <= 64);
  }

  static GenericContainer<?> redis;
  static DisposableServer backend;
  static RSAKey key;
  static ConfigurableApplicationContext app;
  static AtomicReference<String> relayedAuthorization;
  static AtomicInteger backendInvocations;
  static AtomicInteger failedPostInvocations;
  static AtomicInteger profileAvatarInvocations;
  static HttpClient client =
      HttpClient.newBuilder()
          .version(HttpClient.Version.HTTP_1_1)
          .connectTimeout(Duration.ofSeconds(3))
          .build();
  static int port;

  @BeforeAll
  static void start() throws Exception {
    key = new RSAKeyGenerator(2048).keyID("test-key").generate();
    redis = new GenericContainer<>("redis:7.4.2-alpine").withExposedPorts(6379);
    redis.start();
    backend =
        HttpServer.create()
            .host("127.0.0.1")
            .port(0)
            .route(
                r ->
                    r.get(
                            "/jwks",
                            (q, s) ->
                                s.header("Content-Type", "application/json")
                                    .sendString(
                                        Mono.just(new JWKSet(key.toPublicJWK()).toString())))
                        .get(
                            "/api/slow",
                            (q, s) ->
                                Mono.delay(Duration.ofSeconds(6))
                                    .thenMany(s.sendString(Mono.just("late"))))
                        .get(
                            "/api/upstream-502",
                            (q, s) ->
                                s.status(io.netty.handler.codec.http.HttpResponseStatus.BAD_GATEWAY)
                                    .header("Content-Type", "application/problem+json")
                                    .sendString(Mono.just("{\"code\":\"UPSTREAM_502\"}")))
                        .get(
                            "/api/upstream-503",
                            (q, s) ->
                                s.status(
                                        io.netty.handler.codec.http.HttpResponseStatus
                                            .SERVICE_UNAVAILABLE)
                                    .header("Content-Type", "application/problem+json")
                                    .header("Retry-After", "9")
                                    .sendString(Mono.just("{\"code\":\"UPSTREAM_503\"}")))
                        .get(
                            "/api/upstream-504",
                            (q, s) ->
                                s.status(
                                        io.netty.handler.codec.http.HttpResponseStatus
                                            .GATEWAY_TIMEOUT)
                                    .header("Content-Type", "application/problem+json")
                                    .sendString(Mono.just("{\"code\":\"UPSTREAM_504\"}")))
                        .get("/api/relay", (q, s) -> relayAndCapture(q, s))
                        .get(
                            "/api/v1/profiles/{userId}/avatar",
                            (q, s) -> {
                              profileAvatarInvocations.incrementAndGet();
                              return relayAndCapture(q, s);
                            })
                        .get(
                            "/api/test",
                            (q, s) -> {
                              backendInvocations.incrementAndGet();
                              return s.header(
                                      "X-Seen-Traceparent",
                                      Objects.toString(
                                          q.requestHeaders().get("traceparent"), "absent"))
                                  .sendString(
                                      Mono.just(
                                          "ok|"
                                              + q.requestHeaders().get("X-Forwarded-For")
                                              + "|"
                                              + q.requestHeaders().get("X-Correlation-Id")
                                              + "|"
                                              + q.requestHeaders().get("Authorization")));
                            })
                        .post(
                            "/api/replay",
                            (q, s) -> {
                              failedPostInvocations.incrementAndGet();
                              return s.status(
                                      io.netty.handler.codec.http.HttpResponseStatus
                                          .SERVICE_UNAVAILABLE)
                                  .header("Content-Type", "application/problem+json")
                                  .sendString(Mono.just("{\"code\":\"UPSTREAM_503\"}"));
                            })
                        .post(
                            "/api/v1/conversations/{conversationId}/messages",
                            GatewayTest::relayAndCapture)
                        .get("/api/role", (q, s) -> s.sendString(Mono.just("role-ok")))
                        .post(
                            "/api/v1/profiles/me/tutor/verification-requests",
                            GatewayTest::relayAndCapture)
                        .post(
                            "/api/v1/admin/tutors/{userId}/verification",
                            GatewayTest::relayAndCapture)
                        .post(
                            "/api/v1/auth/register",
                            (q, s) -> s.sendString(Mono.just("registered")))
                        .post("/api/v1/auth/login", (q, s) -> s.sendString(Mono.just("logged-in")))
                        .post(
                            "/api/v1/auth/token/refresh",
                            (q, s) -> s.sendString(Mono.just("refreshed"))))
            .bindNow();
    relayedAuthorization = new AtomicReference<>();
    backendInvocations = new AtomicInteger();
    failedPostInvocations = new AtomicInteger();
    profileAvatarInvocations = new AtomicInteger();
    app =
        new SpringApplicationBuilder(GatewayApplication.class)
            .profiles("local-test")
            .properties("spring.config.location=classpath:/gateway-test.yaml")
            .initializers(
                context ->
                    context
                        .getEnvironment()
                        .getPropertySources()
                        .addFirst(
                            new MapPropertySource(
                                "gateway-test",
                                Map.ofEntries(
                                    Map.entry("server.port", "0"),
                                    Map.entry("spring.data.redis.host", redis.getHost()),
                                    Map.entry(
                                        "spring.data.redis.port",
                                        redis.getMappedPort(6379).toString()),
                                    Map.entry("gateway.issuer", "https://issuer.test"),
                                    Map.entry("gateway.audience", "gateway-test"),
                                    Map.entry(
                                        "gateway.jwks",
                                        "http://127.0.0.1:" + backend.port() + "/jwks"),
                                    Map.entry(
                                        "gateway.key-secret",
                                        "test-only-32-byte-key-material-123456789"),
                                    Map.entry("gateway.origins[0]", "https://frontend.test"),
                                    Map.entry("gateway.routes[0].id", "test"),
                                    Map.entry("gateway.routes[0].path", "/api/test"),
                                    Map.entry("gateway.routes[0].methods[0]", "GET"),
                                    Map.entry(
                                        "gateway.routes[0].target",
                                        "http://127.0.0.1:" + backend.port()),
                                    Map.entry("gateway.routes[0].limit", "3"),
                                    Map.entry("gateway.routes[0].window-ms", "1000"),
                                    Map.entry("gateway.routes[1].id", "slow"),
                                    Map.entry("gateway.routes[1].path", "/api/slow"),
                                    Map.entry("gateway.routes[1].methods[0]", "GET"),
                                    Map.entry(
                                        "gateway.routes[1].target",
                                        "http://127.0.0.1:" + backend.port()),
                                    Map.entry("gateway.routes[1].limit", "10"),
                                    Map.entry("gateway.routes[1].window-ms", "1000"),
                                    Map.entry("gateway.routes[7].id", "upstream-502"),
                                    Map.entry("gateway.routes[7].path", "/api/upstream-502"),
                                    Map.entry("gateway.routes[7].methods[0]", "GET"),
                                    Map.entry(
                                        "gateway.routes[7].target",
                                        "http://127.0.0.1:" + backend.port()),
                                    Map.entry("gateway.routes[7].limit", "10"),
                                    Map.entry("gateway.routes[7].window-ms", "1000"),
                                    Map.entry("gateway.routes[8].id", "upstream-503"),
                                    Map.entry("gateway.routes[8].path", "/api/upstream-503"),
                                    Map.entry("gateway.routes[8].methods[0]", "GET"),
                                    Map.entry(
                                        "gateway.routes[8].target",
                                        "http://127.0.0.1:" + backend.port()),
                                    Map.entry("gateway.routes[8].limit", "10"),
                                    Map.entry("gateway.routes[8].window-ms", "1000"),
                                    Map.entry("gateway.routes[9].id", "upstream-504"),
                                    Map.entry("gateway.routes[9].path", "/api/upstream-504"),
                                    Map.entry("gateway.routes[9].methods[0]", "GET"),
                                    Map.entry(
                                        "gateway.routes[9].target",
                                        "http://127.0.0.1:" + backend.port()),
                                    Map.entry("gateway.routes[9].limit", "10"),
                                    Map.entry("gateway.routes[9].window-ms", "1000"),
                                    Map.entry("gateway.routes[10].id", "replay"),
                                    Map.entry("gateway.routes[10].path", "/api/replay"),
                                    Map.entry("gateway.routes[10].methods[0]", "POST"),
                                    Map.entry(
                                        "gateway.routes[10].target",
                                        "http://127.0.0.1:" + backend.port()),
                                    Map.entry("gateway.routes[10].limit", "10"),
                                    Map.entry("gateway.routes[10].window-ms", "1000"),
                                    Map.entry("gateway.routes[11].id", "refused"),
                                    Map.entry("gateway.routes[11].path", "/api/refused"),
                                    Map.entry("gateway.routes[11].methods[0]", "GET"),
                                    Map.entry("gateway.routes[11].target", "http://127.0.0.1:1"),
                                    Map.entry("gateway.routes[11].limit", "10"),
                                    Map.entry("gateway.routes[11].window-ms", "1000"),
                                    Map.entry("gateway.routes[14].id", "messaging-send-message"),
                                    Map.entry(
                                        "gateway.routes[14].path",
                                        "/api/v1/conversations/{conversationId}/messages"),
                                    Map.entry("gateway.routes[14].methods[0]", "POST"),
                                    Map.entry(
                                        "gateway.routes[14].target",
                                        "http://127.0.0.1:" + backend.port()),
                                    Map.entry("gateway.routes[14].relay-token", "true"),
                                    Map.entry("gateway.routes[14].limit", "10"),
                                    Map.entry("gateway.routes[14].window-ms", "1000"),
                                    Map.entry("gateway.routes[15].id", "profile-public-avatar"),
                                    Map.entry(
                                        "gateway.routes[15].path",
                                        "/api/v1/profiles/{userId}/avatar"),
                                    Map.entry("gateway.routes[15].methods[0]", "GET"),
                                    Map.entry(
                                        "gateway.routes[15].target",
                                        "http://127.0.0.1:" + backend.port()),
                                    Map.entry("gateway.routes[15].public-route", "false"),
                                    Map.entry("gateway.routes[15].relay-token", "true"),
                                    Map.entry("gateway.routes[15].enabled", "true"),
                                    Map.entry("gateway.routes[15].limit", "10"),
                                    Map.entry("gateway.routes[15].window-ms", "1000"),
                                    Map.entry("gateway.routes[2].id", "relay"),
                                    Map.entry("gateway.routes[2].path", "/api/relay"),
                                    Map.entry("gateway.routes[2].methods[0]", "GET"),
                                    Map.entry(
                                        "gateway.routes[2].target",
                                        "http://127.0.0.1:" + backend.port()),
                                    Map.entry("gateway.routes[2].relay-token", "true"),
                                    Map.entry("gateway.routes[2].limit", "10"),
                                    Map.entry("gateway.routes[2].window-ms", "1000"),
                                    Map.entry("gateway.routes[3].id", "identity-register"),
                                    Map.entry("gateway.routes[3].path", "/api/v1/auth/register"),
                                    Map.entry("gateway.routes[3].methods[0]", "POST"),
                                    Map.entry(
                                        "gateway.routes[3].target",
                                        "http://127.0.0.1:" + backend.port()),
                                    Map.entry("gateway.routes[3].public-route", "true"),
                                    Map.entry("gateway.routes[3].limit", "10"),
                                    Map.entry("gateway.routes[3].window-ms", "1000"),
                                    Map.entry("gateway.routes[4].id", "identity-login"),
                                    Map.entry("gateway.routes[4].path", "/api/v1/auth/login"),
                                    Map.entry("gateway.routes[4].methods[0]", "POST"),
                                    Map.entry(
                                        "gateway.routes[4].target",
                                        "http://127.0.0.1:" + backend.port()),
                                    Map.entry("gateway.routes[4].public-route", "true"),
                                    Map.entry("gateway.routes[4].limit", "10"),
                                    Map.entry("gateway.routes[4].window-ms", "1000"),
                                    Map.entry("gateway.routes[5].id", "identity-refresh"),
                                    Map.entry(
                                        "gateway.routes[5].path", "/api/v1/auth/token/refresh"),
                                    Map.entry("gateway.routes[5].methods[0]", "POST"),
                                    Map.entry(
                                        "gateway.routes[5].target",
                                        "http://127.0.0.1:" + backend.port()),
                                    Map.entry("gateway.routes[5].public-route", "true"),
                                    Map.entry("gateway.routes[5].limit", "10"),
                                    Map.entry("gateway.routes[5].window-ms", "1000"),
                                    Map.entry("gateway.routes[6].id", "role-test"),
                                    Map.entry("gateway.routes[6].path", "/api/role"),
                                    Map.entry("gateway.routes[6].methods[0]", "GET"),
                                    Map.entry(
                                        "gateway.routes[6].target",
                                        "http://127.0.0.1:" + backend.port()),
                                    Map.entry("gateway.routes[6].role", "TUTOR"),
                                    Map.entry("gateway.routes[6].limit", "10"),
                                    Map.entry("gateway.routes[6].window-ms", "1000"),
                                    Map.entry(
                                        "gateway.routes[12].id", "profile-verification-request"),
                                    Map.entry(
                                        "gateway.routes[12].path",
                                        "/api/v1/profiles/me/tutor/verification-requests"),
                                    Map.entry("gateway.routes[12].methods[0]", "POST"),
                                    Map.entry(
                                        "gateway.routes[12].target",
                                        "http://127.0.0.1:" + backend.port()),
                                    Map.entry("gateway.routes[12].relay-token", "true"),
                                    Map.entry("gateway.routes[12].limit", "20"),
                                    Map.entry("gateway.routes[12].window-ms", "60000"),
                                    Map.entry(
                                        "gateway.routes[13].id",
                                        "profile-admin-tutor-verification"),
                                    Map.entry(
                                        "gateway.routes[13].path",
                                        "/api/v1/admin/tutors/{userId}/verification"),
                                    Map.entry("gateway.routes[13].methods[0]", "POST"),
                                    Map.entry(
                                        "gateway.routes[13].target",
                                        "http://127.0.0.1:" + backend.port()),
                                    Map.entry("gateway.routes[13].relay-token", "true"),
                                    Map.entry("gateway.routes[13].role", "ADMIN"),
                                    Map.entry("gateway.routes[13].limit", "30"),
                                    Map.entry("gateway.routes[13].window-ms", "60000"),
                                    Map.entry("management.tracing.export.enabled", "false"),
                                    Map.entry("logging.level.root", "INFO")))))
            .run();
    port = ((WebServerApplicationContext) app).getWebServer().getPort();
  }

  @AfterAll
  static void stop() {
    if (app != null) app.close();
    if (backend != null) backend.disposeNow();
    if (redis != null) redis.stop();
  }

  static String token(String actor, String audience) throws Exception {
    var now = Instant.now();
    return signedToken("at+jwt", validClaims(actor, audience, now.plusSeconds(60)).build(), key);
  }

  static String tokenWithRole(String actor, String audience, String role) throws Exception {
    return signedToken(
        "at+jwt",
        validClaims(actor, audience, Instant.now().plusSeconds(60))
            .claim("roles", List.of(role))
            .build(),
        key);
  }

  static JWTClaimsSet.Builder validClaims(String actor, String audience, Instant expiration) {
    var now = Instant.now();
    return new JWTClaimsSet.Builder()
        .issuer("https://issuer.test")
        .audience(audience)
        .subject(
            UUID.nameUUIDFromBytes(actor.getBytes(java.nio.charset.StandardCharsets.UTF_8))
                .toString())
        .expirationTime(Date.from(expiration))
        .notBeforeTime(Date.from(now.minusSeconds(1)))
        .issueTime(Date.from(now))
        .claim(
            "sid",
            UUID.nameUUIDFromBytes(
                    (actor + ":sid").getBytes(java.nio.charset.StandardCharsets.UTF_8))
                .toString())
        .claim("auth_version", 1)
        .claim("roles", List.of("TUTOR"))
        .jwtID(
            UUID.nameUUIDFromBytes(
                    (actor + ":jti").getBytes(java.nio.charset.StandardCharsets.UTF_8))
                .toString());
  }

  static String signedToken(String type, JWTClaimsSet claims, RSAKey signingKey) throws Exception {
    var jwt =
        new SignedJWT(
            new JWSHeader.Builder(JWSAlgorithm.RS256)
                .keyID("test-key")
                .type(new JOSEObjectType(type))
                .build(),
            claims);
    jwt.sign(new RSASSASigner(signingKey));
    return jwt.serialize();
  }

  @Test
  void rejectsMalformedIdentityClaimsEvenWithValidSignature() throws Exception {
    var now = Instant.now();
    var malformed =
        new SignedJWT(
            new JWSHeader.Builder(JWSAlgorithm.RS256)
                .keyID("test-key")
                .type(new JOSEObjectType("at+jwt"))
                .build(),
            new JWTClaimsSet.Builder()
                .issuer("https://issuer.test")
                .audience("gateway-test")
                .subject("not-a-uuid")
                .expirationTime(Date.from(now.plusSeconds(60)))
                .notBeforeTime(Date.from(now.minusSeconds(1)))
                .issueTime(Date.from(now))
                .claim("sid", "not-a-uuid")
                .claim("auth_version", 0)
                .claim("roles", List.of("not a role"))
                .build());
    malformed.sign(new RSASSASigner(key));
    assertEquals(401, get("/api/test", malformed.serialize()).statusCode());
  }

  @Test
  void rejectsEachJwtValidationCauseIndependently() throws Exception {
    assertEquals(
        401,
        get(
                "/api/test",
                signedToken(
                    "JWT",
                    validClaims("wrong-type", "gateway-test", Instant.now().plusSeconds(60))
                        .build(),
                    key))
            .statusCode());
    assertEquals(
        401,
        get(
                "/api/test",
                signedToken(
                    "at+jwt",
                    validClaims("wrong-issuer", "gateway-test", Instant.now().plusSeconds(60))
                        .issuer("https://other.test")
                        .build(),
                    key))
            .statusCode());
    assertEquals(
        401,
        get(
                "/api/test",
                signedToken(
                    "at+jwt",
                    validClaims("wrong-audience", "gateway-test", Instant.now().plusSeconds(60))
                        .audience("other")
                        .build(),
                    key))
            .statusCode());
    assertEquals(
        401,
        get(
                "/api/test",
                signedToken(
                    "at+jwt",
                    validClaims("expired", "gateway-test", Instant.now().minusSeconds(60)).build(),
                    key))
            .statusCode());
    var otherKey = new RSAKeyGenerator(2048).keyID("test-key").generate();
    assertEquals(
        401,
        get(
                "/api/test",
                signedToken(
                    "at+jwt",
                    validClaims("wrong-signature", "gateway-test", Instant.now().plusSeconds(60))
                        .build(),
                    otherKey))
            .statusCode());
  }

  @Test
  void rejectsMalformedClaimTypesAndMissingOrEmptyRoles() throws Exception {
    assertEquals(
        401,
        get(
                "/api/test",
                signedToken(
                    "at+jwt",
                    validClaims("bad-sid", "gateway-test", Instant.now().plusSeconds(60))
                        .claim("sid", 7)
                        .build(),
                    key))
            .statusCode());
    assertEquals(
        401,
        get(
                "/api/test",
                signedToken(
                    "at+jwt",
                    validClaims("bad-version", "gateway-test", Instant.now().plusSeconds(60))
                        .claim("auth_version", "one")
                        .build(),
                    key))
            .statusCode());
    assertEquals(
        401,
        get(
                "/api/test",
                signedToken(
                    "at+jwt",
                    validClaims("bad-roles-type", "gateway-test", Instant.now().plusSeconds(60))
                        .claim("roles", "TUTOR")
                        .build(),
                    key))
            .statusCode());
    assertEquals(
        401,
        get(
                "/api/test",
                signedToken(
                    "at+jwt",
                    validClaims("empty-roles", "gateway-test", Instant.now().plusSeconds(60))
                        .claim("roles", List.of())
                        .build(),
                    key))
            .statusCode());
    var missingRoles =
        new JWTClaimsSet.Builder()
            .issuer("https://issuer.test")
            .audience("gateway-test")
            .subject(UUID.randomUUID().toString())
            .expirationTime(Date.from(Instant.now().plusSeconds(60)))
            .notBeforeTime(Date.from(Instant.now().minusSeconds(1)))
            .issueTime(new Date())
            .claim("sid", UUID.randomUUID().toString())
            .claim("auth_version", 1)
            .build();
    assertEquals(401, get("/api/test", signedToken("at+jwt", missingRoles, key)).statusCode());
  }

  static HttpResponse<String> get(String path, String bearer, String... headers) throws Exception {
    var b = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).GET();
    if (bearer != null) b.header("Authorization", "Bearer " + bearer);
    for (int i = 0; i < headers.length; i += 2) b.header(headers[i], headers[i + 1]);
    return client.send(b.build(), HttpResponse.BodyHandlers.ofString());
  }

  static HttpResponse<String> post(String path, String body) throws Exception {
    return post(path, body, null);
  }

  static HttpResponse<String> post(String path, String body, String bearer) throws Exception {
    var builder =
        HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
            .header("Content-Type", "application/json");
    if (bearer != null) builder.header("Authorization", "Bearer " + bearer);
    var request = builder.POST(HttpRequest.BodyPublishers.ofString(body)).build();
    return client.send(request, HttpResponse.BodyHandlers.ofString());
  }

  static reactor.core.publisher.Mono<Void> relayAndCapture(
      reactor.netty.http.server.HttpServerRequest request,
      reactor.netty.http.server.HttpServerResponse response) {
    relayedAuthorization.set(request.requestHeaders().get("Authorization"));
    return response.sendString(Mono.just("relayed")).then();
  }

  @Test
  void routesAuthenticatedRequestAndStripsSpoofedHeadersAndToken() throws Exception {
    var r =
        get(
            "/api/test",
            token("route-user", "gateway-test"),
            "X-Forwarded-For",
            "1.2.3.4",
            "X-Correlation-Id",
            "safe-id");
    assertEquals(200, r.statusCode());
    assertEquals("ok|null|safe-id|null", r.body());
    assertEquals("nosniff", r.headers().firstValue("X-Content-Type-Options").orElseThrow());
  }

  @Test
  void relaysOnlyTheValidatedBearerTokenOnExplicitRelayRoute() throws Exception {
    var bearer = token("relay", "gateway-test");
    var r = get("/api/relay", bearer);
    assertEquals(200, r.statusCode());
    assertEquals("Bearer " + bearer, relayedAuthorization.get());
  }

  @Test
  void publicAvatarRequiresJwtAndRelaysItForProfileAuthorization() throws Exception {
    var actor = "profile-avatar-owner";
    var target =
        UUID.nameUUIDFromBytes(actor.getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
    var path = "/api/v1/profiles/" + target + "/avatar";
    relayedAuthorization.set(null);

    var missing = get(path, null);
    assertEquals(401, missing.statusCode());
    assertEquals(0, profileAvatarInvocations.get());

    var invalid = get(path, "not-a-jwt");
    assertEquals(401, invalid.statusCode());
    assertEquals(0, profileAvatarInvocations.get());

    var bearer = token(actor, "gateway-test");
    var authorized = get(path, bearer);
    assertEquals(200, authorized.statusCode());
    assertEquals(1, profileAvatarInvocations.get());
    assertEquals("Bearer " + bearer, relayedAuthorization.get());
  }

  @Test
  void routesConversationMessageWithValidatedBearerToken() throws Exception {
    assertEquals(
        401, post("/api/v1/conversations/" + UUID.randomUUID() + "/messages", "{}").statusCode());

    var bearer = token("messaging-sender", "gateway-test");
    var response = post("/api/v1/conversations/" + UUID.randomUUID() + "/messages", "{}", bearer);

    assertEquals(200, response.statusCode());
    assertEquals("Bearer " + bearer, relayedAuthorization.get());
  }

  @Test
  void allowsOnlyTheApprovedAnonymousIdentityPostRoutes() throws Exception {
    assertEquals("registered", post("/api/v1/auth/register", "{}").body());
    assertEquals("logged-in", post("/api/v1/auth/login", "{}").body());
    assertEquals("refreshed", post("/api/v1/auth/token/refresh", "{}").body());
    assertEquals(401, post("/api/test", "{}").statusCode());
  }

  @Test
  void enforcesConfiguredIdentityRoles() throws Exception {
    assertEquals(
        200, get("/api/role", tokenWithRole("tutor", "gateway-test", "TUTOR")).statusCode());
    var forbidden = get("/api/role", tokenWithRole("learner", "gateway-test", "LEARNER"));
    assertEquals(403, forbidden.statusCode());
    assertTrue(forbidden.headers().firstValue("WWW-Authenticate").isEmpty());
  }

  @Test
  void relaysTutorApplicationForLearnerAndRestrictsDecisionsToAdmins() throws Exception {
    String submit = "/api/v1/profiles/me/tutor/verification-requests";
    String decision = "/api/v1/admin/tutors/7adbe344-bb2d-42a2-9e82-8ed64639b030/verification";
    var learner = tokenWithRole("applicant", "gateway-test", "LEARNER");
    var admin = tokenWithRole("reviewer", "gateway-test", "ADMIN");
    assertEquals(401, post(submit, "{}").statusCode());
    assertEquals("relayed", post(submit, "{}", learner).body());
    assertEquals("Bearer " + learner, relayedAuthorization.get());
    assertEquals(403, post(decision, "{\"status\":\"VERIFIED\"}", learner).statusCode());
    assertEquals("relayed", post(decision, "{\"status\":\"REJECTED\"}", admin).body());
    assertEquals("Bearer " + admin, relayedAuthorization.get());
  }

  @Test
  void deniesMissingInvalidAndWrongAudienceTokens() throws Exception {
    var missing = get("/api/test", null);
    assertEquals(401, missing.statusCode());
    assertEquals("Bearer", missing.headers().firstValue("WWW-Authenticate").orElseThrow());
    assertTrue(missing.body().contains("\"status\":401"));
    assertFalse(missing.body().contains("Bearer "));
    var invalid = get("/api/test", "invalid");
    assertEquals(401, invalid.statusCode());
    assertEquals("Bearer", invalid.headers().firstValue("WWW-Authenticate").orElseThrow());
    var r = get("/api/test", token("a", "other"));
    assertEquals(401, r.statusCode());
    assertEquals("Bearer", r.headers().firstValue("WWW-Authenticate").orElseThrow());
    assertTrue(
        r.headers().firstValue("Content-Type").orElse("").contains("application/problem+json"));
  }

  @Test
  void deniesUnknownPathsMethodsAndActuator() throws Exception {
    assertEquals(403, get("/internal/v1/profiles/a", token("a", "gateway-test")).statusCode());
    assertEquals(403, get("/actuator/env", token("a", "gateway-test")).statusCode());
    assertEquals(200, get("/actuator/health/liveness", null).statusCode());
  }

  @Test
  void corsAllowsOnlyExplicitOrigins() throws Exception {
    var allowed =
        get("/api/test", token("cors", "gateway-test"), "Origin", "https://frontend.test");
    assertEquals(
        "https://frontend.test",
        allowed.headers().firstValue("Access-Control-Allow-Origin").orElseThrow());
    assertEquals(
        "X-Request-Id, X-Correlation-Id, Retry-After, X-Trace-Id, X-RateLimit-Limit, X-RateLimit-Remaining, X-RateLimit-Reset, X-Page, X-Size, X-Has-Next",
        allowed.headers().firstValue("Access-Control-Expose-Headers").orElseThrow());
    assertEquals(
        403,
        get("/api/test", token("cors", "gateway-test"), "Origin", "https://evil.test")
            .statusCode());
  }

  @Test
  void corsPreflightAllowsApprovedOriginAndRejectsUntrustedOrigin() throws Exception {
    backendInvocations.set(0);
    var allowed = preflight("https://frontend.test", "GET", "Authorization");
    assertEquals(200, allowed.statusCode());
    assertEquals(
        "https://frontend.test",
        allowed.headers().firstValue("Access-Control-Allow-Origin").orElseThrow());
    assertEquals("GET", allowed.headers().firstValue("Access-Control-Allow-Methods").orElseThrow());
    assertTrue(allowed.headers().firstValue("Access-Control-Allow-Credentials").isEmpty());
    assertEquals(0, backendInvocations.get());

    for (var rejected :
        List.of(
            preflight("https://evil.test", "GET", "Authorization"),
            preflight("https://frontend.test", "GET", "X-Unapproved"),
            preflight("https://frontend.test", "TRACE", "Authorization"))) {
      assertEquals(403, rejected.statusCode());
      assertTrue(rejected.headers().firstValue("Access-Control-Allow-Origin").isEmpty());
      assertTrue(rejected.headers().firstValue("Access-Control-Allow-Credentials").isEmpty());
      assertEquals(0, backendInvocations.get());
    }
  }

  static HttpResponse<String> preflight(String origin, String method, String headers)
      throws Exception {
    return client.send(
        HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/test"))
            .method("OPTIONS", HttpRequest.BodyPublishers.noBody())
            .header("Origin", origin)
            .header("Access-Control-Request-Method", method)
            .header("Access-Control-Request-Headers", headers)
            .build(),
        HttpResponse.BodyHandlers.ofString());
  }

  @Test
  void preservesValidUpstreamGatewayErrorsWithoutRewritingThem() throws Exception {
    var badGateway = get("/api/upstream-502", token("upstream-502", "gateway-test"));
    assertEquals(502, badGateway.statusCode());
    assertEquals("{\"code\":\"UPSTREAM_502\"}", badGateway.body());
    assertTrue(
        badGateway.headers().firstValue("Content-Type").orElseThrow().contains("problem+json"));
    assertTrue(badGateway.headers().firstValue("WWW-Authenticate").isEmpty());
    assertFalse(badGateway.body().contains("Exception"));

    var unavailable = get("/api/upstream-503", token("upstream-503", "gateway-test"));
    assertEquals(503, unavailable.statusCode());
    assertEquals("9", unavailable.headers().firstValue("Retry-After").orElseThrow());
    assertEquals("{\"code\":\"UPSTREAM_503\"}", unavailable.body());
    assertTrue(unavailable.headers().firstValue("WWW-Authenticate").isEmpty());

    var timeout = get("/api/upstream-504", token("upstream-504", "gateway-test"));
    assertEquals(504, timeout.statusCode());
    assertEquals("{\"code\":\"UPSTREAM_504\"}", timeout.body());
    assertTrue(timeout.headers().firstValue("Content-Type").orElseThrow().contains("problem+json"));
    assertTrue(timeout.headers().firstValue("WWW-Authenticate").isEmpty());
    assertFalse(timeout.body().contains("Exception"));
  }

  @Test
  void refusedUpstreamConnectionIsBoundedAndMappedWithoutBearerChallenge() throws Exception {
    long start = System.nanoTime();
    var refused = get("/api/refused", token("refused", "gateway-test"));
    assertEquals(503, refused.statusCode());
    assertTrue(refused.headers().firstValue("Content-Type").orElseThrow().contains("problem+json"));
    assertTrue(refused.body().contains("UPSTREAM_UNAVAILABLE"));
    assertTrue(refused.headers().firstValue("WWW-Authenticate").isEmpty());
    assertFalse(refused.body().contains("Exception"));
    assertTrue(Duration.ofNanos(System.nanoTime() - start).toSeconds() < 4);
  }

  @Test
  void failedPostIsNotAutomaticallyReplayed() throws Exception {
    failedPostInvocations.set(0);
    var response = post("/api/replay", "{\"value\":\"once\"}", token("post", "gateway-test"));
    assertEquals(503, response.statusCode());
    assertEquals("{\"code\":\"UPSTREAM_503\"}", response.body());
    assertEquals(1, failedPostInvocations.get());
  }

  @Test
  void rejectsExpiredTokensAndDoesNotTrustSessionCookies() throws Exception {
    var expired =
        get(
            "/api/test",
            signedToken(
                "at+jwt",
                validClaims("expired", "gateway-test", Instant.now().minusSeconds(300)).build(),
                key));
    assertEquals(401, expired.statusCode());
    assertEquals("Bearer", expired.headers().firstValue("WWW-Authenticate").orElseThrow());
    assertEquals(401, get("/api/test", null, "Cookie", "SESSION=untrusted").statusCode());
  }

  @Test
  void forwardedIdentityCannotEvadeActorQuota() throws Exception {
    var t = token("spoof-quota", "gateway-test");
    for (int i = 0; i < 3; i++)
      assertEquals(200, get("/api/test", t, "X-Forwarded-For", "198.51.100." + i).statusCode());
    assertEquals(429, get("/api/test", t, "X-Forwarded-For", "203.0.113.99").statusCode());
    assertEquals(200, get("/api/test", token("other-actor", "gateway-test")).statusCode());
  }

  @Test
  void quotaRejectsWithoutCallingBackendAndExpires() throws Exception {
    var t = token("quota", "gateway-test");
    for (int i = 0; i < 3; i++) assertEquals(200, get("/api/test", t).statusCode());
    var r = get("/api/test", t);
    assertEquals(429, r.statusCode());
    assertEquals("1", r.headers().firstValue("Retry-After").orElseThrow());
    assertTrue(r.body().contains("TOO_MANY_REQUESTS"));
    Thread.sleep(1100);
    assertEquals(200, get("/api/test", t).statusCode());
  }

  @Test
  void upstreamTimeoutIsBoundedAndReturnedAsProblemDetails() throws Exception {
    long start = System.nanoTime();
    var r = get("/api/slow", token("slow", "gateway-test"));
    assertEquals(504, r.statusCode());
    assertTrue(
        r.headers().firstValue("Content-Type").orElse("").contains("application/problem+json"));
    assertTrue(Duration.ofNanos(System.nanoTime() - start).toSeconds() < 7);
  }

  @Test
  void streamsRequireASeparateApprovedRoute() throws Exception {
    assertEquals(
        400,
        get("/api/test", token("stream", "gateway-test"), "Accept", "text/event-stream")
            .statusCode());
  }

  @Test
  void distributedLimiterUsesOneAtomicWindowAcrossInstances() throws Exception {
    var factory =
        new org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory(
            redis.getHost(), redis.getMappedPort(6379));
    factory.afterPropertiesSet();
    factory.start();
    try {
      var template = new org.springframework.data.redis.core.ReactiveStringRedisTemplate(factory);
      assertEquals("PONG", template.getConnectionFactory().getReactiveConnection().ping().block());
      var a = new SlidingWindowLimiter(template);
      var b = new SlidingWindowLimiter(template);
      var decisions =
          reactor.core.publisher.Flux.range(0, 80)
              .flatMap(i -> (i % 2 == 0 ? a : b).check("rl:v1:concurrent", 7, 500), 80)
              .collectList()
              .block();
      assertEquals(7, decisions.stream().filter(SlidingWindowLimiter.Decision::allowed).count());
      assertTrue(template.getExpire("rl:v1:concurrent").block().toMillis() > 0);
      Thread.sleep(600);
      assertEquals(Boolean.FALSE, template.hasKey("rl:v1:concurrent").block());
      assertTrue(a.check("rl:v1:concurrent", 7, 500).block().allowed());
    } finally {
      factory.destroy();
    }
  }

  @Test
  void redisOutageFailsClosed() throws Exception {
    redis.getDockerClient().pauseContainerCmd(redis.getContainerId()).exec();
    try {
      long start = System.nanoTime();
      var r = get("/api/test", token("outage", "gateway-test"));
      assertEquals(503, r.statusCode());
      assertTrue(r.body().contains("RATE_LIMIT_UNAVAILABLE"));
      assertTrue(Duration.ofNanos(System.nanoTime() - start).toSeconds() < 4);
    } finally {
      redis.getDockerClient().unpauseContainerCmd(redis.getContainerId()).exec();
    }
  }
}
