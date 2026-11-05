package com.tutornet.identity.infrastructure.config;

import com.tutornet.identity.platform.security.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.*;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "identity.auth.enabled", havingValue = "true")
public class IdentityInternalSecurityConfiguration {
    @Bean
    @Order(0)
    SecurityFilterChain identityInternalChain(
            HttpSecurity http, Environment env, RestAuthenticationEntryPoint entry, RestAccessDeniedHandler denied)
            throws Exception {
        http.securityMatcher("/internal/v1/users/**")
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(e -> e.authenticationEntryPoint(entry).accessDeniedHandler(denied));
        boolean enabled = env.getProperty("identity.integration.enabled", Boolean.class, false);
        if (enabled) {
            String client = env.getRequiredProperty("identity.integration.client-id");
            String hash = env.getRequiredProperty("identity.integration.secret-hash");
            boolean sha256 = hash.matches("\\{sha256}[0-9a-f]{64}");
            boolean bcrypt = hash.matches("\\$2[aby]\\$12\\$[./A-Za-z0-9]{53}");
            if (!client.equals("profile-service") || !(sha256 || bcrypt))
                throw new IllegalArgumentException(
                        "Identity integration requires profile-service and a supported secret hash");
            var users = new InMemoryUserDetailsManager(User.withUsername(client)
                    .password(hash)
                    .authorities("ACCESS_CONTEXT_READ")
                    .build());
            var provider = new DaoAuthenticationProvider(users);
            provider.setPasswordEncoder(
                    sha256
                            ? new com.tutornet.identity.adapter.out.security.InternalServiceSecretEncoder()
                            : new BCryptPasswordEncoder(12));
            http.authenticationProvider(provider)
                    .httpBasic(b -> b.authenticationEntryPoint(entry))
                    .authorizeHttpRequests(a -> a.requestMatchers(HttpMethod.GET, "/internal/v1/users/*/access-context")
                            .hasAuthority("ACCESS_CONTEXT_READ")
                            .anyRequest()
                            .denyAll());
        } else
            http.httpBasic(AbstractHttpConfigurer::disable)
                    .authorizeHttpRequests(a -> a.anyRequest().denyAll());
        return http.build();
    }
}
