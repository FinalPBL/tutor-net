package com.tutornet.notification.platform.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.sun.net.httpserver.HttpServer;
import com.tutornet.notification.platform.configuration.SecurityProperties;
import com.tutornet.notification.platform.web.error.ConfigurationException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/** Tokens are shaped like Identity's (RS256, iss, aud, sub, roles) and signed with a key made for the test. */
class IdentityTokenValidationTest {

    private static final String ISSUER = "https://identity.tutornet.test";
    private static final String AUDIENCE = "tutornet-api";

    private static KeyPair identityKeys;
    private static KeyPair otherKeys;

    @BeforeAll
    static void generateKeys() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        identityKeys = generator.generateKeyPair();
        otherKeys = generator.generateKeyPair();
    }

    private static String sign(KeyPair keys, Consumer<JwtClaimsSet.Builder> claims) {
        return sign(keys, "at+jwt", claims);
    }

    /** Identity sends its access tokens with the header typ "at+jwt" (BE-027). */
    private static String sign(KeyPair keys, String type, Consumer<JwtClaimsSet.Builder> claims) {
        RSAKey key = new RSAKey.Builder((RSAPublicKey) keys.getPublic())
                .privateKey((RSAPrivateKey) keys.getPrivate())
                .keyID("test-key")
                .build();
        Instant now = Instant.now();
        JwtClaimsSet.Builder builder = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .audience(List.of(AUDIENCE))
                .subject("7d4f3c1e-0000-4000-8000-000000000001")
                .issuedAt(now)
                .expiresAt(now.plusSeconds(600))
                .claim("roles", List.of("ADMIN"));
        claims.accept(builder);
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key)))
                .encode(JwtEncoderParameters.from(
                        JwsHeader.with(SignatureAlgorithm.RS256).type(type).build(), builder.build()))
                .getTokenValue();
    }

    private static Jwt decode(String token) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey((RSAPublicKey) identityKeys.getPublic())
                .validateType(false)
                .build();
        decoder.setJwtValidator(SecurityConfiguration.tokenValidator(ISSUER, AUDIENCE));
        return decoder.decode(token);
    }

    @Test
    void acceptsIdentityToken() {
        Jwt jwt = decode(sign(identityKeys, c -> {}));

        assertThat(jwt.getSubject()).isEqualTo("7d4f3c1e-0000-4000-8000-000000000001");
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("ADMIN");
    }

    @Test
    void rejectsTokenSignedByAnotherKey() {
        assertThatThrownBy(() -> decode(sign(otherKeys, c -> {}))).isInstanceOf(JwtException.class);
    }

    @Test
    void rejectsWrongIssuer() {
        assertThatThrownBy(() -> decode(sign(identityKeys, c -> c.issuer("https://evil.test"))))
                .isInstanceOf(JwtException.class)
                .hasMessageContaining("iss");
    }

    @Test
    void rejectsWrongAudience() {
        assertThatThrownBy(() -> decode(sign(identityKeys, c -> c.audience(List.of("profile-service")))))
                .isInstanceOf(JwtException.class)
                .hasMessageContaining("aud");
    }

    @Test
    void rejectsExpiredToken() {
        Instant past = Instant.now().minusSeconds(3600);
        assertThatThrownBy(() -> decode(sign(
                        identityKeys, c -> c.issuedAt(past.minusSeconds(600)).expiresAt(past))))
                .isInstanceOf(JwtException.class)
                .hasMessageContaining("expired");
    }

    @Test
    void rejectsTokenWithoutSubject() {
        assertThatThrownBy(() -> decode(sign(identityKeys, c -> c.claims(m -> m.remove("sub")))))
                .isInstanceOf(JwtException.class)
                .hasMessageContaining("sub");
    }

    @Test
    void rejectsTokenThatIsNotAnAccessToken() {
        assertThatThrownBy(() -> decode(sign(identityKeys, "JWT", c -> {})))
                .isInstanceOf(JwtException.class)
                .hasMessageContaining("at+jwt");
    }

    /** BE-027: the real decoder bean, with keys fetched from a JWKS URL like Identity's, accepts at+jwt. */
    @Test
    void productionDecoderAcceptsIdentityAccessTokens() throws Exception {
        byte[] jwks = new JWKSet(new RSAKey.Builder((RSAPublicKey) identityKeys.getPublic())
                        .keyID("test-key")
                        .build())
                .toString()
                .getBytes(StandardCharsets.UTF_8);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/.well-known/jwks.json", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, jwks.length);
            exchange.getResponseBody().write(jwks);
            exchange.close();
        });
        server.start();
        try {
            String jwksUri = "http://127.0.0.1:" + server.getAddress().getPort() + "/.well-known/jwks.json";
            var decoder = new SecurityConfiguration()
                    .jwtDecoder(new SecurityProperties(
                            SecurityProperties.Mode.JWT, false, List.of(), ISSUER, false, jwksUri, AUDIENCE));

            assertThat(decoder.decode(sign(identityKeys, c -> {})).getSubject())
                    .isEqualTo("7d4f3c1e-0000-4000-8000-000000000001");
            assertThatThrownBy(() -> decoder.decode(sign(identityKeys, "JWT", c -> {})))
                    .isInstanceOf(JwtException.class);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void jwtModeRequiresJwksIssuerAndAudience() {
        SecurityConfiguration configuration = new SecurityConfiguration();
        SecurityProperties missingJwks =
                new SecurityProperties(SecurityProperties.Mode.JWT, false, List.of(), ISSUER, false, null, AUDIENCE);

        assertThatThrownBy(() -> configuration.jwtDecoder(missingJwks))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("jwt-jwk-set-uri");
    }
}
