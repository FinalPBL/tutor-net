package com.tutornet.identity.infrastructure.config;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.tutornet.identity.adapter.out.security.IdentityTokenIssuer;
import com.tutornet.identity.application.port.out.IdentityStore;
import com.tutornet.identity.application.usecase.AuthFailure;
import com.tutornet.identity.domain.IdentityAccount;
import com.tutornet.identity.platform.id.RandomUuidGenerator;
import java.security.*;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;

class IdentityTokenSecurityTest {
    static final Instant NOW = Instant.parse("2026-10-13T00:00:00Z");
    static final UUID USER = UUID.randomUUID(), FAMILY = UUID.randomUUID();
    static final RSAKey KEY = key();
    IdentityStore store = mock(IdentityStore.class);
    IdentityAuthenticationConfiguration config = new IdentityAuthenticationConfiguration();
    IdentityAuthProperties properties = properties("https://identity.example.test", Duration.ofMinutes(10));
    JwtDecoder decoder;
    JwtEncoder encoder = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(KEY)));

    @BeforeEach
    void setup() throws Exception {
        when(store.sessionActive(USER, FAMILY, 1, NOW)).thenReturn(true);
        decoder = config.identityJwtDecoder(KEY, store, properties, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void issuerAndDecoderAgreeAndOpaqueTokensAreRandomHashedAndRedacted() {
        var issuer = new IdentityTokenIssuer(
                encoder,
                new RandomUuidGenerator(),
                properties.issuer(),
                properties.audience(),
                "test",
                properties.accessTtl());
        var account = new IdentityAccount(
                USER, UUID.randomUUID(), "user@example.test", "not-logged", true, "ACTIVE", 1, List.of("LEARNER"));
        String raw = issuer.opaque();
        assertThat(raw).hasSize(43).isNotEqualTo(issuer.opaque());
        assertThat(issuer.hash(raw)).hasSize(64).isNotEqualTo(raw).isEqualTo(issuer.hash(raw));
        assertThatThrownBy(() -> issuer.hash("bad token")).isInstanceOf(AuthFailure.class);
        assertThatThrownBy(() -> issuer.hash(null)).isInstanceOf(AuthFailure.class);
        var jwt = decoder.decode(issuer.access(account, FAMILY, NOW));
        assertThat(jwt.getSubject()).isEqualTo(USER.toString());
        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("LEARNER");
        assertThat(account.toString()).doesNotContain("not-logged", "user@example.test");
    }

    @Test
    void assistantScopeRequiresLearnerRoleInNewSignedAccessTokens() {
        var issuer = new IdentityTokenIssuer(
                encoder,
                new RandomUuidGenerator(),
                properties.issuer(),
                properties.audience(),
                "test",
                properties.accessTtl());
        for (List<String> roles : List.of(
                List.of("LEARNER"),
                List.of("TUTOR", "LEARNER"),
                List.of("TUTOR"),
                List.of("ADMIN"),
                List.<String>of())) {
            var account = new IdentityAccount(
                    USER, UUID.randomUUID(), "user@example.test", "unused", true, "ACTIVE", 1, roles);
            var jwt = decoder.decode(issuer.access(account, FAMILY, NOW));
            assertThat(jwt.getHeaders()).containsEntry("typ", "at+jwt").containsEntry("alg", "RS256");
            assertThat(jwt.getIssuer()).hasToString(properties.issuer());
            assertThat(jwt.getAudience()).containsExactly(properties.audience());
            assertThat(jwt.getClaimAsStringList("roles")).containsExactlyElementsOf(roles);
            if (roles.contains("LEARNER")) {
                assertThat(jwt.getClaims()).containsEntry("scope", "ai.assistant.recommend");
            } else {
                assertThat(jwt.getClaims()).doesNotContainKey("scope");
            }
        }
    }

    @Test
    void decodingPreviouslyIssuedLearnerTokenDoesNotAddAssistantScope() {
        var oldClaims = claims();
        oldClaims.put("roles", List.of("LEARNER"));

        var jwt = decoder.decode(sign(oldClaims, "at+jwt", encoder));

        assertThat(jwt.getClaimAsStringList("roles")).containsExactly("LEARNER");
        assertThat(jwt.getClaims()).doesNotContainKey("scope");
    }

    @Test
    void rejectsWrongIssuerAudienceMissingClaimsWrongTypeAndInvalidSession() {
        Map<String, Object> valid = claims();
        for (String field : List.of("exp", "iat", "sid", "sub", "auth_version")) {
            var values = new HashMap<>(valid);
            values.remove(field);
            assertThatThrownBy(() -> decoder.decode(sign(values, "at+jwt", encoder)))
                    .isInstanceOf(JwtException.class);
        }
        for (var change : Map.<String, Object>of(
                        "iss",
                        "https://attacker.example.test",
                        "aud",
                        List.of("another-service"),
                        "sid",
                        "invalid",
                        "sub",
                        "invalid",
                        "auth_version",
                        2)
                .entrySet()) {
            var values = new HashMap<>(valid);
            values.put(change.getKey(), change.getValue());
            assertThatThrownBy(() -> decoder.decode(sign(values, "at+jwt", encoder)))
                    .isInstanceOf(JwtException.class);
        }
        assertThatThrownBy(() -> decoder.decode(sign(valid, "JWT", encoder))).isInstanceOf(JwtException.class);
        when(store.sessionActive(USER, FAMILY, 1, NOW)).thenReturn(false);
        assertThatThrownBy(() -> decoder.decode(sign(valid, "at+jwt", encoder))).isInstanceOf(JwtException.class);
    }

    @Test
    void rejectsExpiredFutureAndWrongSignatureTokens() {
        var expired = claims();
        expired.put("iat", NOW.minusSeconds(600));
        expired.put("exp", NOW.minusSeconds(1));
        assertThatThrownBy(() -> decoder.decode(sign(expired, "at+jwt", encoder)))
                .isInstanceOf(JwtException.class);
        var future = claims();
        future.put("nbf", NOW.plusSeconds(1));
        assertThatThrownBy(() -> decoder.decode(sign(future, "at+jwt", encoder)))
                .isInstanceOf(JwtException.class);
        JwtEncoder other = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key())));
        assertThatThrownBy(() -> decoder.decode(sign(claims(), "at+jwt", other)))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void rejectsUnsafeConfiguration() {
        assertThatThrownBy(() -> properties("http://identity.example.test", Duration.ofMinutes(10)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> properties("https://identity.example.test", Duration.ofHours(1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> properties("https://identity.example.test?x=y", Duration.ofMinutes(10)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> properties("https://identity.example.test", Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private Map<String, Object> claims() {
        return new HashMap<>(Map.of(
                "iss",
                properties.issuer(),
                "aud",
                List.of(properties.audience()),
                "sub",
                USER.toString(),
                "sid",
                FAMILY.toString(),
                "auth_version",
                1,
                "iat",
                NOW,
                "nbf",
                NOW,
                "exp",
                NOW.plusSeconds(600)));
    }

    private String sign(Map<String, Object> values, String type, JwtEncoder signer) {
        return signer.encode(JwtEncoderParameters.from(
                        JwsHeader.with(SignatureAlgorithm.RS256).type(type).build(),
                        JwtClaimsSet.builder().claims(c -> c.putAll(values)).build()))
                .getTokenValue();
    }

    private static IdentityAuthProperties properties(String issuer, Duration access) {
        return new IdentityAuthProperties(
                issuer,
                "tutornet-api",
                "test",
                "private.pem",
                "public.pem",
                "identity@example.test",
                "https://app.example.test/verify",
                "https://app.example.test/reset",
                access,
                Duration.ofDays(30),
                Duration.ofHours(24),
                Duration.ofMinutes(15),
                Duration.ofMinutes(30));
    }

    private static RSAKey key() {
        try {
            var generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            var key = generator.generateKeyPair();
            return new RSAKey.Builder((RSAPublicKey) key.getPublic())
                    .privateKey((RSAPrivateKey) key.getPrivate())
                    .keyID("test")
                    .build();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
