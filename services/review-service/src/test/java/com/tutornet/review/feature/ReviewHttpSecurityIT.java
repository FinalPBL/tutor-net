package com.tutornet.review.feature;

import static org.assertj.core.api.Assertions.*;

import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.*;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.*;
import com.sun.net.httpserver.HttpServer;
import com.tutornet.review.ReviewApplication;
import com.tutornet.review.application.port.out.ReviewEligibility;
import java.net.*;
import java.net.http.*;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.*;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;

@SpringBootTest(
        classes = {ReviewApplication.class, ReviewHttpSecurityIT.Dependencies.class},
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"platform.security.mode=JWT", "platform.messaging.kafka.enabled=false"})
@Testcontainers(disabledWithoutDocker = true)
class ReviewHttpSecurityIT {
    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:18-alpine");

    static final UUID LEARNER = UUID.randomUUID(), TUTOR = UUID.randomUUID();
    static final RSAKey KEY;
    static final HttpServer ISSUER;
    static final String ISSUER_URL;

    static {
        try {
            KEY = new RSAKeyGenerator(2048).keyID("review-test").generate();
            ISSUER = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            ISSUER_URL = "http://127.0.0.1:" + ISSUER.getAddress().getPort();
            ISSUER.createContext("/jwks", e -> {
                byte[] body =
                        new JWKSet(KEY.toPublicJWK()).toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
                e.getResponseHeaders().set("Content-Type", "application/json");
                e.sendResponseHeaders(200, body.length);
                e.getResponseBody().write(body);
                e.close();
            });
            ISSUER.start();
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @DynamicPropertySource
    static void settings(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", postgres::getJdbcUrl);
        r.add("spring.datasource.username", postgres::getUsername);
        r.add("spring.datasource.password", postgres::getPassword);
        r.add("platform.security.jwt-issuer-uri", () -> ISSUER_URL);
        r.add("review.security.jwk-set-uri", () -> ISSUER_URL + "/jwks");
    }

    @TestConfiguration
    static class Dependencies {
        @Bean
        @Primary
        ReviewEligibility verifiedSession() {
            return relation -> new ReviewEligibility.Evidence(relation, LEARNER, TUTOR, 1);
        }
    }

    @Value("${local.server.port}")
    int port;

    @Autowired
    JdbcTemplate jdbc;

    @AfterAll
    static void stop() {
        ISSUER.stop(0);
    }

    @BeforeEach
    void clear() {
        jdbc.execute("TRUNCATE reviews,tutor_reputation_summaries,platform_outbox_event");
    }

    String token(UUID sub, String audience, String issuer, Instant expiration, List<String> roles) throws Exception {
        return token(sub, audience, issuer, expiration, roles, "at+jwt");
    }

    String token(UUID sub, String audience, String issuer, Instant expiration, List<String> roles, String type)
            throws Exception {
        var claims = new JWTClaimsSet.Builder()
                .subject(sub.toString())
                .issuer(issuer)
                .audience(audience)
                .issueTime(new Date())
                .expirationTime(Date.from(expiration))
                .claim("roles", roles)
                .build();
        var header = new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(KEY.getKeyID());
        if (type != null) header.type(new JOSEObjectType(type));
        var jwt = new SignedJWT(header.build(), claims);
        jwt.sign(new RSASSASigner(KEY));
        return jwt.serialize();
    }

    String token(UUID sub, boolean admin) throws Exception {
        return token(
                sub, "tutornet-api", ISSUER_URL, Instant.now().plusSeconds(300), admin ? List.of("ADMIN") : List.of());
    }

    HttpResponse<String> request(String method, String path, String token, String body) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path));
        if (token != null) builder.header("Authorization", "Bearer " + token);
        if (body != null) builder.header("Content-Type", "application/json");
        return HttpClient.newHttpClient()
                .send(
                        builder.method(
                                        method,
                                        body == null
                                                ? HttpRequest.BodyPublishers.noBody()
                                                : HttpRequest.BodyPublishers.ofString(body))
                                .build(),
                        HttpResponse.BodyHandlers.ofString());
    }

    String body(UUID relationship, int rating) {
        return "{\"learningRelationshipId\":\"" + relationship + "\",\"rating\":" + rating
                + ",\"comment\":\"test comment\"}";
    }

    @Test
    void anonymousWrongAudienceWrongIssuerAndExpiredTokensAreRejected() throws Exception {
        String path = "/api/v1/tutors/" + TUTOR + "/reputation";
        assertThat(request("GET", path, null, null).statusCode()).isEqualTo(401);
        for (String invalid : List.of(
                token(LEARNER, "other", ISSUER_URL, Instant.now().plusSeconds(300), List.of()),
                token(LEARNER, "tutornet-api", "wrong", Instant.now().plusSeconds(300), List.of()),
                token(LEARNER, "tutornet-api", ISSUER_URL, Instant.now().minusSeconds(300), List.of())))
            assertThat(request("GET", path, invalid, null).statusCode()).isEqualTo(401);
    }

    @Test
    void acceptsAtJwtAccessTokensAndRejectsOtherOrMissingTypes() throws Exception {
        String path = "/api/v1/tutors/" + TUTOR + "/reputation";
        String validAccessToken = token(LEARNER, false);
        assertThat(request("GET", path, validAccessToken, null).statusCode()).isEqualTo(200);

        for (String invalidType : List.of(
                token(LEARNER, "tutornet-api", ISSUER_URL, Instant.now().plusSeconds(300), List.of(), "JWT"),
                token(LEARNER, "tutornet-api", ISSUER_URL, Instant.now().plusSeconds(300), List.of(), null)))
            assertThat(request("GET", path, invalidType, null).statusCode()).isEqualTo(401);

        int signatureStart = validAccessToken.lastIndexOf('.') + 1;
        char signatureCharacter = validAccessToken.charAt(signatureStart);
        String invalidSignature = validAccessToken.substring(0, signatureStart)
                + (signatureCharacter == 'A' ? 'B' : 'A')
                + validAccessToken.substring(signatureStart + 1);
        assertThat(request("GET", path, invalidSignature, null).statusCode()).isEqualTo(401);
    }

    @Test
    void learnerCreatesOnlyOnceAdminHidesAndReadRedacts() throws Exception {
        UUID relationship = UUID.randomUUID();
        var result = request("POST", "/api/v1/reviews", token(LEARNER, false), body(relationship, 5));
        assertThat(result.statusCode()).isEqualTo(201);
        String location = result.headers().firstValue("Location").orElseThrow();
        UUID reviewId = UUID.fromString(location.substring(location.lastIndexOf('/') + 1));
        assertThat(request("POST", "/api/v1/reviews", token(LEARNER, false), body(relationship, 5))
                        .statusCode())
                .isEqualTo(409);
        String moderate = "/api/v1/admin/reviews/" + reviewId + "/visibility";
        assertThat(request("PATCH", moderate, token(LEARNER, false), "{\"status\":\"HIDDEN\"}")
                        .statusCode())
                .isEqualTo(403);
        assertThat(request("PATCH", moderate, token(UUID.randomUUID(), true), "{\"status\":\"HIDDEN\"}")
                        .statusCode())
                .isEqualTo(200);
        var hidden = request("GET", location, token(LEARNER, false), null);
        assertThat(hidden.body()).contains("\"comment\":null").doesNotContain("test comment");
        assertThat(request("GET", "/api/v1/tutors/" + TUTOR + "/reputation", token(LEARNER, false), null)
                        .body())
                .contains("\"reviewCount\":1");
        assertThat(request("DELETE", location, token(LEARNER, false), null).statusCode())
                .isEqualTo(405);
    }

    @Test
    void rejectsWrongLearnerInvalidRatingsAndPagination() throws Exception {
        assertThat(request("POST", "/api/v1/reviews", token(TUTOR, false), body(UUID.randomUUID(), 5))
                        .statusCode())
                .isEqualTo(403);
        assertThat(request("POST", "/api/v1/reviews", token(LEARNER, false), body(UUID.randomUUID(), 6))
                        .statusCode())
                .isEqualTo(400);
        assertThat(request("GET", "/api/v1/tutors/" + TUTOR + "/reviews?size=101", token(LEARNER, false), null)
                        .statusCode())
                .isEqualTo(400);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM reviews", Integer.class))
                .isZero();
    }
}
