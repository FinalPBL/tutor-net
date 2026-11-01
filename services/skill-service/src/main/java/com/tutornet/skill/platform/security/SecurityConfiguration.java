package com.tutornet.skill.platform.security;

import com.tutornet.skill.platform.configuration.SecurityProperties;
import com.tutornet.skill.platform.web.error.ConfigurationException;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtDecoders;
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
            http.oauth2ResourceServer(oauth2 -> oauth2.jwt(jwt -> jwt.jwtAuthenticationConverter(rolesConverter()))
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

    // Identity issues plain role names (e.g. ADMIN) in the "roles" claim; expose them as ROLE_* authorities.
    static JwtAuthenticationConverter rolesConverter() {
        JwtGrantedAuthoritiesConverter roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName("roles");
        roles.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(roles);
        return converter;
    }

    // @PreAuthorize rules apply only with real tokens; PERMIT_ALL (local/test) stays open by design.
    @Configuration(proxyBeanMethods = false)
    @EnableMethodSecurity
    @ConditionalOnProperty(prefix = "platform.security", name = "mode", havingValue = "JWT")
    static class MethodSecurityConfiguration {}

    @Bean
    @ConditionalOnProperty(prefix = "platform.security", name = "mode", havingValue = "JWT")
    JwtDecoder jwtDecoder(SecurityProperties properties) {
        if (properties.jwtIssuerUri() == null || properties.jwtIssuerUri().isBlank()) {
            throw new ConfigurationException("platform.security.jwt-issuer-uri is required when SECURITY_MODE=JWT");
        }
        return JwtDecoders.fromIssuerLocation(properties.jwtIssuerUri());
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
