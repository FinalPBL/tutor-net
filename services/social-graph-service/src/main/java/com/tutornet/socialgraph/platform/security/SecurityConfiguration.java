package com.tutornet.socialgraph.platform.security;

import com.tutornet.socialgraph.platform.configuration.SecurityProperties;
import com.tutornet.socialgraph.platform.web.error.ConfigurationException;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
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
            RestAccessDeniedHandler accessDeniedHandler,
            Environment environment)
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
            http.oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults())
                    .authenticationEntryPoint(authenticationEntryPoint)
                    .accessDeniedHandler(accessDeniedHandler));

        http.authorizeHttpRequests(auth -> {
            if (properties.mode() == SecurityProperties.Mode.JWT
                    && "127.0.0.1".equals(environment.getProperty("server.address"))
                    && environment.getProperty("springdoc.swagger-ui.enabled", Boolean.class, false)) {
                auth.requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs", "/v3/api-docs/**")
                        .permitAll();
            }
            auth.requestMatchers("/actuator/health", "/actuator/health/**").permitAll();
            if (properties.mode() == SecurityProperties.Mode.JWT) {
                auth.requestMatchers("/internal/api/v1/connections/**")
                        .hasAuthority("SCOPE_social-graph.connection.read");
            } else {
                auth.requestMatchers("/internal/api/v1/connections/**").denyAll();
            }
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

    @Bean
    @ConditionalOnProperty(prefix = "platform.security", name = "mode", havingValue = "JWT")
    JwtDecoder jwtDecoder(SecurityProperties properties) {
        if (properties.jwtIssuerUri() == null || properties.jwtIssuerUri().isBlank()) {
            throw new ConfigurationException("platform.security.jwt-issuer-uri is required when SECURITY_MODE=JWT");
        }
        if (properties.jwtAudience() == null || properties.jwtAudience().isBlank()) {
            throw new ConfigurationException("platform.security.jwt-audience is required when SECURITY_MODE=JWT");
        }
        NimbusJwtDecoder decoder =
                properties.jwtJwkSetUri() == null || properties.jwtJwkSetUri().isBlank()
                        ? NimbusJwtDecoder.withIssuerLocation(properties.jwtIssuerUri())
                                .validateType(false)
                                .build()
                        : NimbusJwtDecoder.withJwkSetUri(properties.jwtJwkSetUri())
                                .validateType(false)
                                .build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                new JwtTimestampValidator(), new JwtIssuerValidator(properties.jwtIssuerUri()), jwt -> {
                    String type = String.valueOf(jwt.getHeaders().get("typ"));
                    boolean valid = ("at+jwt".equals(type) || "JWT".equals(type))
                            && jwt.getAudience() != null
                            && jwt.getAudience().contains(properties.jwtAudience())
                            && jwt.getExpiresAt() != null
                            && jwt.getIssuedAt() != null;
                    return valid
                            ? OAuth2TokenValidatorResult.success()
                            : OAuth2TokenValidatorResult.failure(new OAuth2Error(
                                    "invalid_token", "Token type, audience or required timestamps are invalid.", null));
                }));
        return decoder;
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(SecurityProperties properties) {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(properties.corsAllowedOrigins());
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of(
                "Authorization", "Content-Type", "If-Match", "X-Request-Id", "X-Correlation-Id", "Idempotency-Key"));
        configuration.setExposedHeaders(List.of("ETag", "Location", "X-Request-Id", "X-Correlation-Id"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
