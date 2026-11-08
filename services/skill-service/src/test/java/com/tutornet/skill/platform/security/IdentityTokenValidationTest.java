package com.tutornet.skill.platform.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.tutornet.skill.platform.configuration.SecurityProperties;
import com.tutornet.skill.platform.web.error.ConfigurationException;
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
                .claim("sid", "7d4f3c1e-0000-4000-8000-000000000002")
                .claim("auth_version", 1)
                .claim("roles", List.of("ADMIN"));
        claims.accept(builder);
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key)))
                .encode(JwtEncoderParameters.from(
                        JwsHeader.with(SignatureAlgorithm.RS256).type("at+jwt").build(), builder.build()))
                .getTokenValue();
    }

    private static Jwt decode(String token) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey((RSAPublicKey) identityKeys.getPublic())
                .validateType(false)
                .jwtProcessorCustomizer(processor -> processor.setJWSTypeVerifier((type, context) -> {}))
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
    void rejectsTokenWithWrongType() {
        String token = new NimbusJwtEncoder(
                        new ImmutableJWKSet<>(new JWKSet(new RSAKey.Builder((RSAPublicKey) identityKeys.getPublic())
                                .privateKey((RSAPrivateKey) identityKeys.getPrivate())
                                .keyID("test-key")
                                .build())))
                .encode(JwtEncoderParameters.from(
                        JwsHeader.with(SignatureAlgorithm.RS256).type("JWT").build(),
                        JwtClaimsSet.builder()
                                .issuer(ISSUER)
                                .audience(List.of(AUDIENCE))
                                .subject("7d4f3c1e-0000-4000-8000-000000000001")
                                .issuedAt(Instant.now())
                                .expiresAt(Instant.now().plusSeconds(600))
                                .claim("sid", "7d4f3c1e-0000-4000-8000-000000000002")
                                .claim("auth_version", 1)
                                .claim("roles", List.of("ADMIN"))
                                .build()))
                .getTokenValue();

        assertThatThrownBy(() -> decode(token)).isInstanceOf(JwtException.class);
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
