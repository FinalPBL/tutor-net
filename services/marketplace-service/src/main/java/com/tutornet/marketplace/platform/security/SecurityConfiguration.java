package com.tutornet.marketplace.platform.security;

import com.tutornet.marketplace.platform.configuration.SecurityProperties;
import com.tutornet.marketplace.platform.web.error.ConfigurationException;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration(proxyBeanMethods = false)
public class SecurityConfiguration {
    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            SecurityProperties properties,
            RestAuthenticationEntryPoint authenticationEntryPoint,
            RestAccessDeniedHandler accessDeniedHandler)
            throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex ->
                        ex.authenticationEntryPoint(authenticationEntryPoint).accessDeniedHandler(accessDeniedHandler));

        if (properties.corsEnabled()) http.cors(Customizer.withDefaults());
        else http.cors(AbstractHttpConfigurer::disable);
        if (properties.mode() == SecurityProperties.Mode.JWT)
            http.oauth2ResourceServer(
                    oauth2 -> oauth2.jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
                            .authenticationEntryPoint(authenticationEntryPoint)
                            .accessDeniedHandler(accessDeniedHandler));

        http.authorizeHttpRequests(auth -> {
            auth.requestMatchers("/actuator/health", "/actuator/health/**").permitAll();
            if (properties.permitPrometheusUnauthenticated()) {
                auth.requestMatchers("/actuator/prometheus").permitAll();
            }
            if (properties.mode() == SecurityProperties.Mode.PERMIT_ALL)
                auth.anyRequest().permitAll();
            else if (properties.mode() == SecurityProperties.Mode.JWT)
                auth.anyRequest().authenticated();
            else auth.anyRequest().denyAll();
        });
        return http.build();
    }

    static JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter scopes = new JwtGrantedAuthoritiesConverter();
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> {
            var authorities = new java.util.ArrayList<>(scopes.convert(jwt));
            var roles = jwt.getClaimAsStringList("roles");
            if (roles != null)
                roles.stream()
                        .filter(role -> role != null && !role.isBlank())
                        .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                        .forEach(authorities::add);
            return authorities;
        });
        return converter;
    }

    @Bean
    @ConditionalOnProperty(prefix = "platform.security", name = "mode", havingValue = "JWT")
    JwtDecoder jwtDecoder(SecurityProperties properties) {
        // Identity publishes only /.well-known/jwks.json (no OIDC discovery), so keys come from the JWKS URL.
        require(properties.jwtJwkSetUri(), "platform.security.jwt-jwk-set-uri");
        require(properties.jwtIssuerUri(), "platform.security.jwt-issuer-uri");
        require(properties.jwtAudience(), "platform.security.jwt-audience");
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(properties.jwtJwkSetUri())
                .jwsAlgorithm(SignatureAlgorithm.RS256)
                .validateType(false) // Identity types its access tokens "at+jwt"; tokenValidator checks that
                .build();
        decoder.setJwtValidator(tokenValidator(properties.jwtIssuerUri(), properties.jwtAudience()));
        return decoder;
    }

    // Signature is checked by the decoder; this checks the token type, expiry, issuer, audience and that a
    // subject is present.
    static OAuth2TokenValidator<Jwt> tokenValidator(String issuer, String audience) {
        return new DelegatingOAuth2TokenValidator<Jwt>(
                jwt -> "at+jwt".equals(jwt.getHeaders().get("typ"))
                        ? OAuth2TokenValidatorResult.success()
                        : OAuth2TokenValidatorResult.failure(
                                new OAuth2Error("invalid_token", "Access token type must be at+jwt", null)),
                new JwtTimestampValidator(),
                new JwtIssuerValidator(issuer),
                new JwtClaimValidator<Instant>(JwtClaimNames.EXP, Objects::nonNull),
                new JwtClaimValidator<String>(JwtClaimNames.SUB, sub -> sub != null && !sub.isBlank()),
                new JwtClaimValidator<List<String>>(JwtClaimNames.AUD, aud -> aud != null && aud.contains(audience)));
    }

    private static void require(String value, String property) {
        if (value == null || value.isBlank()) {
            throw new ConfigurationException(property + " is required when SECURITY_MODE=JWT");
        }
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(SecurityProperties properties) {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(properties.corsAllowedOrigins());
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of(
                "Authorization", "Content-Type", "If-Match", "X-Request-Id", "X-Correlation-Id", "Idempotency-Key"));
        configuration.setExposedHeaders(
                List.of("ETag", "Location", "X-Request-Id", "X-Correlation-Id", "X-Total-Count", "X-Has-Next"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
