package com.tutornet.profile.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

class ProfileIdentityTokenValidationTest {
    private static final String ISSUER = "https://identity.tutornet.test";
    private static final String AUDIENCE = "tutornet-api";

    @Test
    void acceptsIdentityAccessTokenType() {
        assertThat(ProfileSecurityConfiguration.tokenValidator(ISSUER, AUDIENCE, Clock.fixed(NOW, ZoneOffset.UTC))
                        .validate(jwt("at+jwt"))
                        .hasErrors())
                .isFalse();
    }

    @Test
    void rejectsNonIdentityAccessTokenType() {
        assertThat(ProfileSecurityConfiguration.tokenValidator(ISSUER, AUDIENCE, Clock.fixed(NOW, ZoneOffset.UTC))
                        .validate(jwt("JWT")))
                .matches(result -> result.hasErrors());
    }

    @Test
    void rejectsExpiredToken() {
        assertThat(ProfileSecurityConfiguration.tokenValidator(ISSUER, AUDIENCE, fixedClock())
                        .validate(jwt("at+jwt", NOW.minusSeconds(600), NOW.minusSeconds(1), null, ISSUER, AUDIENCE)))
                .matches(result -> result.hasErrors());
    }

    @Test
    void rejectsTokenBeforeNotBefore() {
        assertThat(ProfileSecurityConfiguration.tokenValidator(ISSUER, AUDIENCE, fixedClock())
                        .validate(jwt("at+jwt", NOW, NOW.plusSeconds(600), NOW.plusSeconds(1), ISSUER, AUDIENCE)))
                .matches(result -> result.hasErrors());
    }

    @Test
    void rejectsFutureIssuedToken() {
        assertThat(ProfileSecurityConfiguration.tokenValidator(ISSUER, AUDIENCE, fixedClock())
                        .validate(jwt("at+jwt", NOW.plusSeconds(1), NOW.plusSeconds(600), null, ISSUER, AUDIENCE)))
                .matches(result -> result.hasErrors());
    }

    @Test
    void rejectsWrongIssuerAndAudience() {
        var validator = ProfileSecurityConfiguration.tokenValidator(ISSUER, AUDIENCE, fixedClock());

        assertThat(validator.validate(jwt("at+jwt", NOW, NOW.plusSeconds(600), null, "https://wrong", AUDIENCE)))
                .matches(result -> result.hasErrors());
        assertThat(validator.validate(jwt("at+jwt", NOW, NOW.plusSeconds(600), null, ISSUER, "wrong-audience")))
                .matches(result -> result.hasErrors());
    }

    private static final Instant NOW = Instant.parse("2026-11-09T00:00:00Z");

    private static Clock fixedClock() {
        return Clock.fixed(NOW, ZoneOffset.UTC);
    }

    private static Jwt jwt(String type) {
        return jwt(type, NOW, NOW.plusSeconds(600), null, ISSUER, AUDIENCE);
    }

    private static Jwt jwt(
            String type, Instant issuedAt, Instant expiresAt, Instant notBefore, String issuer, String audience) {
        return Jwt.withTokenValue("test-token")
                .headers(headers -> headers.put("typ", type))
                .issuer(issuer)
                .audience(List.of(audience))
                .subject("7d4f3c1e-0000-4000-8000-000000000001")
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .notBefore(notBefore)
                .claim("sid", "7d4f3c1e-0000-4000-8000-000000000002")
                .claim("auth_version", 1)
                .claim("roles", List.of("ADMIN"))
                .build();
    }
}
