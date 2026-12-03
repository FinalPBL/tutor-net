package com.tutornet.socialgraph.platform.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.sun.net.httpserver.HttpServer;
import com.tutornet.socialgraph.platform.configuration.SecurityProperties;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

class IdentityJwtCompatibilityTest {
    private static final String ISSUER = "http://localhost:8081";
    private static final String SUBJECT = "00000000-0000-0000-0000-000000000001";
    private static RSAKey key;
    private HttpServer jwks;
    private JwtDecoder decoder;

    @BeforeAll
    static void signingKey() throws Exception {
        key = new RSAKeyGenerator(2048).keyID("identity-test").generate();
    }

    @BeforeEach
    void setUp() throws Exception {
        jwks = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        jwks.createContext("/.well-known/jwks.json", exchange -> {
            byte[] body = new JWKSet(key.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (var output = exchange.getResponseBody()) {
                output.write(body);
            }
        });
        jwks.start();
        var properties = new SecurityProperties(
                SecurityProperties.Mode.JWT,
                false,
                List.of(),
                ISSUER,
                "http://127.0.0.1:" + jwks.getAddress().getPort() + "/.well-known/jwks.json",
                "tutornet-api",
                false);
        decoder = new SecurityConfiguration().jwtDecoder(properties);
    }

    @AfterEach
    void stop() {
        jwks.stop(0);
    }

    @Test
    void acceptsIdentityRs256AccessTokenWithoutIssuerDiscoveryEndpoint() {
        var decoded = decoder.decode(
                token(key, ISSUER, "tutornet-api", "at+jwt", Instant.now().plusSeconds(600)));
        assertThat(decoded.getSubject()).isEqualTo(SUBJECT);
        assertThat(decoded.getClaimAsStringList("roles")).containsExactly("LEARNER");
    }

    @Test
    void rejectsWrongAudience() {
        assertRejected(token(key, ISSUER, "other-api", "at+jwt", Instant.now().plusSeconds(600)));
    }

    @Test
    void rejectsWrongIssuer() {
        assertRejected(token(
                key,
                "http://localhost/untrusted",
                "tutornet-api",
                "at+jwt",
                Instant.now().plusSeconds(600)));
    }

    @Test
    void rejectsExpiredAccessToken() {
        assertRejected(
                token(key, ISSUER, "tutornet-api", "at+jwt", Instant.now().minusSeconds(120)));
    }

    @Test
    void rejectsUnsupportedTokenType() {
        assertRejected(
                token(key, ISSUER, "tutornet-api", "id+jwt", Instant.now().plusSeconds(600)));
    }

    @Test
    void rejectsTokenSignedByDifferentPrivateKey() throws Exception {
        RSAKey other = new RSAKeyGenerator(2048).keyID("identity-test").generate();
        assertRejected(
                token(other, ISSUER, "tutornet-api", "at+jwt", Instant.now().plusSeconds(600)));
    }

    private void assertRejected(String token) {
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }

    private String token(RSAKey signingKey, String issuer, String audience, String type, Instant expires) {
        Instant issued = expires.isBefore(Instant.now()) ? expires.minusSeconds(600) : Instant.now();
        var claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .audience(List.of(audience))
                .subject(SUBJECT)
                .issuedAt(issued)
                .notBefore(issued)
                .expiresAt(expires)
                .claim("roles", List.of("LEARNER"))
                .build();
        var encoder = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(signingKey)));
        return encoder.encode(JwtEncoderParameters.from(
                        JwsHeader.with(SignatureAlgorithm.RS256)
                                .keyId("identity-test")
                                .type(type)
                                .build(),
                        claims))
                .getTokenValue();
    }
}
