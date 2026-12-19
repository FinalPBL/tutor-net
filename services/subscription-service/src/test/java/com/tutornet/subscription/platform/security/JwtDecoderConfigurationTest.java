package com.tutornet.subscription.platform.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import com.tutornet.subscription.platform.configuration.SecurityProperties;
import com.tutornet.subscription.platform.web.error.ConfigurationException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

class JwtDecoderConfigurationTest {
    private static final String ISSUER = "http://127.0.0.1:1/issuer";
    private static final String AUDIENCE = "tutornet-api";

    private RSAKey signingKey;
    private HttpServer jwksServer;
    private SecurityConfiguration configuration;

    @BeforeEach
    void setUp() throws Exception {
        java.security.KeyPairGenerator generator = java.security.KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        java.security.KeyPair keyPair = generator.generateKeyPair();
        signingKey = new RSAKey.Builder((java.security.interfaces.RSAPublicKey) keyPair.getPublic())
                .privateKey((java.security.interfaces.RSAPrivateKey) keyPair.getPrivate())
                .keyID("subscription-test-key")
                .build();
        jwksServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        byte[] jwks = new JWKSet(signingKey.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
        jwksServer.createContext("/jwks", exchange -> {
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, jwks.length);
            exchange.getResponseBody().write(jwks);
            exchange.close();
        });
        jwksServer.start();
        configuration = new SecurityConfiguration();
    }

    @AfterEach
    void tearDown() {
        if (jwksServer != null) jwksServer.stop(0);
    }

    @Test
    void decodesDirectJwksAndRequiresExpectedIssuerAndAudience() throws Exception {
        JwtDecoder decoder = decoder(ISSUER, AUDIENCE);

        Jwt decoded = decoder.decode(token(ISSUER, AUDIENCE));
        assertThat(decoded.getIssuer().toString()).isEqualTo(ISSUER);
        assertThat(decoded.getAudience()).contains(AUDIENCE);
        assertThatThrownBy(() -> decoder.decode(token("http://other-issuer.example.test", AUDIENCE)))
                .isInstanceOf(JwtException.class);
        assertThatThrownBy(() -> decoder.decode(token(ISSUER, "another-api")))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void requiresJwksIssuerAndAudienceWhenJwtModeIsEnabled() {
        assertThatThrownBy(() -> configuration.jwtDecoder(properties(null, ISSUER, AUDIENCE)))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("jwt-jwk-set-uri");
        assertThatThrownBy(() -> configuration.jwtDecoder(properties(jwksUri(), null, AUDIENCE)))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("jwt-issuer-uri");
        assertThatThrownBy(() -> configuration.jwtDecoder(properties(jwksUri(), ISSUER, null)))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("jwt-audience");
    }

    private JwtDecoder decoder(String issuer, String audience) {
        return configuration.jwtDecoder(properties(jwksUri(), issuer, audience));
    }

    private SecurityProperties properties(String jwkSetUri, String issuer, String audience) {
        return new SecurityProperties(
                SecurityProperties.Mode.JWT, false, List.of(), issuer, jwkSetUri, audience, false);
    }

    private String jwksUri() {
        return "http://127.0.0.1:" + jwksServer.getAddress().getPort() + "/jwks";
    }

    private String token(String issuer, String audience) throws JOSEException {
        Instant now = Instant.now();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(issuer)
                .audience(audience)
                .subject("subscription-test-user")
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(60)))
                .build();
        SignedJWT jwt = new SignedJWT(
                new JWSHeader.Builder(JWSAlgorithm.RS256)
                        .type(new JOSEObjectType("at+jwt"))
                        .keyID(signingKey.getKeyID())
                        .build(),
                claims);
        jwt.sign(new RSASSASigner(signingKey));
        return jwt.serialize();
    }
}
