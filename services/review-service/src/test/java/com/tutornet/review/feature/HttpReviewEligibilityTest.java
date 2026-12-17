package com.tutornet.review.feature;

import static org.assertj.core.api.Assertions.*;

import com.sun.net.httpserver.HttpServer;
import com.tutornet.review.adapter.out.http.HttpReviewEligibility;
import com.tutornet.review.domain.ReviewFailure;
import java.net.InetSocketAddress;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.AfterEach;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.client.RestClient;

class HttpReviewEligibilityTest {
    HttpServer server;
    String url;
    UUID relation = UUID.randomUUID(), learner = UUID.randomUUID(), tutor = UUID.randomUUID();
    AtomicReference<String> query = new AtomicReference<>(), authorization = new AtomicReference<>();

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        url = "http://127.0.0.1:" + server.getAddress().getPort() + "/eligibility";
    }

    @AfterEach
    void stop() {
        server.stop(0);
        SecurityContextHolder.clearContext();
    }

    void response(int status, String body) {
        server.createContext("/eligibility", exchange -> {
            query.set(exchange.getRequestURI().getQuery());
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            byte[] bytes = body.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    @Test
    void exercisesRealHttpAndDeserialization() {
        response(
                200,
                "{\"learningRelationshipId\":\"" + relation + "\",\"learnerUserId\":\"" + learner
                        + "\",\"tutorUserId\":\"" + tutor + "\",\"completedSessionCount\":1}");
        SecurityContextHolder.getContext().setAuthentication(authentication("learner-token"));
        var result = new HttpReviewEligibility(RestClient.create(), url).verify(relation);
        assertThat(result.learnerUserId()).isEqualTo(learner);
        assertThat(result.completedSessionCount()).isEqualTo(1);
        assertThat(query.get()).isEqualTo("learningRelationshipId=" + relation);
        assertThat(authorization.get()).isEqualTo("Bearer learner-token");
    }

    @Test
    void upstreamFailureIsUnavailable() {
        response(503, "{}");
        assertThatThrownBy(() -> new HttpReviewEligibility(RestClient.create(), url).verify(relation))
                .isInstanceOf(ReviewFailure.class)
                .hasMessageContaining("could not be verified");
    }

    @Test
    void malformedResponseIsUnavailable() {
        response(200, "not json");
        assertThatThrownBy(() -> new HttpReviewEligibility(RestClient.create(), url).verify(relation))
                .isInstanceOf(ReviewFailure.class);
    }

    @Test
    void missingConfigurationIsUnavailable() {
        assertThatThrownBy(() -> new HttpReviewEligibility(RestClient.create(), "").verify(relation))
                .isInstanceOf(ReviewFailure.class);
    }

    @Test
    void missingValidatedBearerIsUnavailable() {
        response(200, "{}");
        assertThatThrownBy(() -> new HttpReviewEligibility(RestClient.create(), url).verify(relation))
                .isInstanceOf(ReviewFailure.class);
    }

    private static JwtAuthenticationToken authentication(String token) {
        return new JwtAuthenticationToken(Jwt.withTokenValue(token)
                .header("alg", "none")
                .claim("sub", "learner")
                .build());
    }
}
