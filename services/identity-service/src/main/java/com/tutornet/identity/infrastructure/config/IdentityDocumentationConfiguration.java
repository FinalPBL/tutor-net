package com.tutornet.identity.infrastructure.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.util.List;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

@Configuration(proxyBeanMethods = false)
@Profile("local-docs")
public class IdentityDocumentationConfiguration {
    @Bean
    @Order(-1)
    SecurityFilterChain identityDocumentationChain(HttpSecurity http) throws Exception {
        return http.securityMatcher(
                        "/swagger-ui/**", "/swagger-ui.html", "/v3/api-docs", "/v3/api-docs/**", "/v3/api-docs.yaml")
                .authorizeHttpRequests(a -> a.requestMatchers(HttpMethod.GET, "/**")
                        .permitAll()
                        .anyRequest()
                        .denyAll())
                .build();
    }

    @Bean
    OpenApiCustomizer identityDocumentation() {
        return api -> {
            api.getInfo().title("TutorNET Identity API");
            if (api.getComponents() == null) api.setComponents(new Components());
            api.getComponents()
                    .addSecuritySchemes(
                            "bearerAuth",
                            new SecurityScheme()
                                    .type(SecurityScheme.Type.HTTP)
                                    .scheme("bearer")
                                    .bearerFormat("JWT"))
                    .addSecuritySchemes(
                            "serviceBasic",
                            new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("basic"));
            api.getPaths().forEach((path, item) -> item.readOperations().forEach(operation -> {
                if (path.startsWith("/internal/")) {
                    operation.setSecurity(List.of(new SecurityRequirement().addList("serviceBasic")));
                } else if (path.startsWith("/api/v1/users/")
                        || path.startsWith("/api/v1/admin/")
                        || path.equals("/api/v1/auth/me")) {
                    operation.setSecurity(List.of(new SecurityRequirement().addList("bearerAuth")));
                } else {
                    operation.setSecurity(List.of());
                }
            }));
        };
    }
}
