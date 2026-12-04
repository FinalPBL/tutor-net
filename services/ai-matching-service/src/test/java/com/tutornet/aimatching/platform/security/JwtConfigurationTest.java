package com.tutornet.aimatching.platform.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tutornet.aimatching.platform.configuration.SecurityProperties;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

class JwtConfigurationTest {
    private static final String ISSUER = "http://identity.local";
    private static final String JWKS = "http://identity.local/.well-known/jwks.json";
    private static final String AUDIENCE = "tutornet-api";

    @Test
    void validTypedConfigurationBuildsAJwtDecoderWithoutNetworkAccess() {
        JwtDecoder decoder = new SecurityConfiguration().jwtDecoder(properties());
        assertThat(decoder).isNotNull();
    }

    @Test
    void jwtModeRequiresIssuerJwksAndAudience() {
        SecurityConfiguration configuration = new SecurityConfiguration();
        assertThatThrownBy(() -> configuration.jwtDecoder(properties("", JWKS, AUDIENCE)))
                .hasMessageContaining("jwt-issuer-uri");
        assertThatThrownBy(() -> configuration.jwtDecoder(properties(ISSUER, "", AUDIENCE)))
                .hasMessageContaining("jwt-jwk-set-uri");
        assertThatThrownBy(() -> configuration.jwtDecoder(properties(ISSUER, JWKS, "")))
                .hasMessageContaining("jwt-audience");
    }

    @Test
    void validatorRejectsWrongAlgorithmTypeIssuerAudienceAndSubject() {
        var validator = SecurityConfiguration.tokenValidator(ISSUER, AUDIENCE);
        assertThat(validate(validator, jwt("RS256", "at+jwt", ISSUER, AUDIENCE, "subject"))).isTrue();
        assertThat(validate(validator, jwt("HS256", "at+jwt", ISSUER, AUDIENCE, "subject"))).isFalse();
        assertThat(validate(validator, jwt("RS256", "JWT", ISSUER, AUDIENCE, "subject"))).isFalse();
        assertThat(validate(validator, jwt("RS256", "at+jwt", "wrong", AUDIENCE, "subject"))).isFalse();
        assertThat(validate(validator, jwt("RS256", "at+jwt", ISSUER, "wrong", "subject"))).isFalse();
        assertThat(validate(validator, jwt("RS256", "at+jwt", ISSUER, AUDIENCE, ""))).isFalse();
    }

    @Test
    void compatibilityConstructorKeepsLocalDenyAllDefaultsTyped() {
        SecurityProperties properties = new SecurityProperties(SecurityProperties.Mode.DENY_ALL, false, List.of(), null, false);
        assertThat(properties.mode()).isEqualTo(SecurityProperties.Mode.DENY_ALL);
        assertThat(properties.jwtAudience()).isEqualTo(AUDIENCE);
        assertThat(properties.jwtJwkSetUri()).isEmpty();
    }

    private static SecurityProperties properties() {
        return properties(ISSUER, JWKS, AUDIENCE);
    }

    private static SecurityProperties properties(String issuer, String jwks, String audience) {
        return new SecurityProperties(SecurityProperties.Mode.JWT, false, List.of(), issuer, jwks, audience, false);
    }

    private static Jwt jwt(String algorithm, String type, String issuer, String audience, String subject) {
        return Jwt.withTokenValue("test-token")
                .header("alg", algorithm)
                .header("typ", type)
                .issuer(issuer)
                .audience(List.of(audience))
                .subject(subject)
                .issuedAt(Instant.now().minusSeconds(5))
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
    }

    private static boolean validate(
            org.springframework.security.oauth2.core.OAuth2TokenValidator<Jwt> validator, Jwt jwt) {
        OAuth2TokenValidatorResult result = validator.validate(jwt);
        return !result.hasErrors();
    }
}
