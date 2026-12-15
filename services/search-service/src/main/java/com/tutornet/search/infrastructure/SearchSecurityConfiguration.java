package com.tutornet.search.infrastructure;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.proc.DefaultJOSEObjectTypeVerifier;
import com.tutornet.search.platform.security.RestAccessDeniedHandler;
import com.tutornet.search.platform.security.RestAuthenticationEntryPoint;
import java.net.URI;
import java.util.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "search", name = "enabled", havingValue = "true")
public class SearchSecurityConfiguration {
    @Bean
    @Order(10)
    SecurityFilterChain searchSecurity(
            HttpSecurity http, SearchProperties p, RestAuthenticationEntryPoint entry, RestAccessDeniedHandler denied)
            throws Exception {
        if (p.issuer().isBlank() || p.jwkSetUri().isBlank() || p.audience().isBlank())
            throw new IllegalArgumentException("Search requires issuer, jwk-set-uri and audience");
        URI keys = URI.create(p.jwkSetUri());
        if (!"https".equals(keys.getScheme())
                && !("http".equals(keys.getScheme())
                        && Set.of("localhost", "127.0.0.1", "[::1]").contains(keys.getHost())))
            throw new IllegalArgumentException("JWKS requires HTTPS outside loopback");
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(p.jwkSetUri())
                .validateType(false)
                .jwtProcessorCustomizer(processor -> processor.setJWSTypeVerifier(new DefaultJOSEObjectTypeVerifier<>(
                        new HashSet<>(Arrays.asList(null, JOSEObjectType.JWT, new JOSEObjectType("at+jwt"))))))
                .build();
        OAuth2TokenValidator<Jwt> audience = jwt -> jwt.getAudience().contains(p.audience())
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Invalid Search audience", null));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                new JwtTimestampValidator(),
                new JwtIssuerValidator(p.issuer()),
                new JwtClaimValidator<java.time.Instant>(JwtClaimNames.EXP, Objects::nonNull),
                audience));
        http.securityMatcher("/api/v1/search/**", "/internal/v1/search/**")
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(e -> e.authenticationEntryPoint(entry).accessDeniedHandler(denied))
                .oauth2ResourceServer(o -> o.authenticationEntryPoint(entry)
                        .accessDeniedHandler(denied)
                        .jwt(j -> j.decoder(decoder).jwtAuthenticationConverter(jwt -> {
                            var authorities = new HashSet<SimpleGrantedAuthority>();
                            var roles = jwt.getClaimAsStringList("roles");
                            if (roles != null)
                                roles.stream()
                                        .filter(Set.of("LEARNER", "TUTOR")::contains)
                                        .forEach(role -> authorities.add(new SimpleGrantedAuthority("ROLE_" + role)));
                            return new JwtAuthenticationToken(jwt, authorities);
                        })))
                .authorizeHttpRequests(auth -> auth.requestMatchers(
                                org.springframework.http.HttpMethod.GET,
                                "/api/v1/search/tutors",
                                "/api/v1/search/tutors/snapshot")
                        .hasRole("LEARNER")
                        .requestMatchers(org.springframework.http.HttpMethod.GET, "/api/v1/search/opportunities")
                        .hasRole("TUTOR")
                        .requestMatchers("/internal/v1/search/**")
                        .access((authentication, context) -> {
                            var a = authentication.get();
                            if (!(a instanceof JwtAuthenticationToken token)) return new AuthorizationDecision(false);
                            var jwt = token.getToken();
                            String client = jwt.getClaimAsString("client_id"), scope = jwt.getClaimAsString("scope");
                            return new AuthorizationDecision(client != null
                                    && p.operatorClientIds().contains(client)
                                    && scope != null
                                    && Arrays.asList(scope.split(" ")).contains("search.rebuild"));
                        })
                        .anyRequest()
                        .denyAll());
        return http.build();
    }
}
