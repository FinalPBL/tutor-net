package com.tutornet.profile.infrastructure;

import com.tutornet.profile.platform.security.*;
import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@ConditionalOnProperty(name = "platform.security.mode", havingValue = "JWT")
public class ProfileSecurityConfiguration {
    @Bean
    @Primary
    JwtDecoder profileDecoder(
            @Value("${identity.jwks-uri}") String jwks,
            @Value("${identity.issuer}") String issuer,
            @Value("${identity.audience:profile-service}") String audience) {
        var d = NimbusJwtDecoder.withJwkSetUri(jwks)
                .jwsAlgorithm(SignatureAlgorithm.RS256)
                .validateType(false)
                .jwtProcessorCustomizer(processor -> processor.setJWSTypeVerifier((type, context) -> {}))
                .build();
        d.setJwtValidator(tokenValidator(issuer, audience, Clock.systemUTC()));
        return d;
    }

    static OAuth2TokenValidator<Jwt> tokenValidator(String issuer, String audience) {
        return tokenValidator(issuer, audience, Clock.systemUTC());
    }

    static OAuth2TokenValidator<Jwt> tokenValidator(String issuer, String audience, Clock clock) {
        var timestamps = new JwtTimestampValidator(Duration.ZERO);
        timestamps.setClock(clock);
        return new DelegatingOAuth2TokenValidator<>(
                jwt -> "at+jwt".equals(jwt.getHeaders().get("typ"))
                        ? OAuth2TokenValidatorResult.success()
                        : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token")),
                timestamps,
                new JwtIssuerValidator(issuer),
                jwt -> jwt.getExpiresAt() != null
                                && jwt.getIssuedAt() != null
                                && !jwt.getIssuedAt().isAfter(clock.instant())
                                && jwt.getSubject() != null
                                && jwt.getAudience().contains(audience)
                        ? OAuth2TokenValidatorResult.success()
                        : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token")));
    }

    @Bean
    @Order(-10)
    SecurityFilterChain profileApiChain(
            HttpSecurity http, RestAuthenticationEntryPoint unauth, RestAccessDeniedHandler denied) throws Exception {
        return http.securityMatcher(
                        "/api/v1/profiles/**",
                        "/api/v1/tutors/**",
                        "/api/v1/learners/**",
                        "/api/v1/locations/**",
                        "/internal/v1/profiles/**")
                .csrf(c -> c.disable())
                .httpBasic(c -> c.disable())
                .formLogin(c -> c.disable())
                .sessionManagement(c -> c.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a.requestMatchers(
                                HttpMethod.GET,
                                "/api/v1/tutors/*",
                                "/api/v1/locations",
                                "/api/v1/locations/*",
                                "/api/v1/profiles/*/avatar",
                                "/api/v1/tutors/*/certificates/*/file")
                        .permitAll()
                        .anyRequest()
                        .authenticated())
                .oauth2ResourceServer(
                        o -> o.jwt(j -> {}).authenticationEntryPoint(unauth).accessDeniedHandler(denied))
                .exceptionHandling(e -> e.authenticationEntryPoint(unauth).accessDeniedHandler(denied))
                .build();
    }
}
