package com.tutornet.identity.platform.idempotency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.identity.platform.configuration.IdempotencyProperties;
import com.tutornet.identity.platform.configuration.SecurityProperties;
import com.tutornet.identity.platform.security.*;
import com.tutornet.identity.platform.web.error.ApiProblemFactory;
import jakarta.servlet.Filter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.core.annotation.OrderUtils;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

@SpringBootTest(
        classes = {
            com.tutornet.identity.platform.configuration.TimeConfiguration.class,
            SecurityConfiguration.class,
            RestAuthenticationEntryPoint.class,
            RestAccessDeniedHandler.class,
            RestSecurityErrorWriter.class,
            ApiProblemFactory.class,
            SpringSecurityCurrentActorProvider.class,
            IdempotencyFilter.class,
            IdempotencySupport.class,
            IdempotencySecurityTest.Config.class,
            IdempotencySecurityTest.Endpoint.class
        },
        properties = {
            "platform.security.mode=JWT",
            "platform.security.jwt-issuer-uri=http://localhost/issuer",
            "platform.idempotency.enabled=true"
        })
class IdempotencySecurityTest {
    @MockitoBean
    JwtDecoder decoder;

    @MockitoBean
    IdempotencyStore store;

    @Autowired
    WebApplicationContext context;

    @Autowired
    IdempotencyFilter idempotency;

    MockMvc mvc;

    @TestConfiguration
    @EnableWebSecurity
    @EnableWebMvc
    @EnableConfigurationProperties({SecurityProperties.class, IdempotencyProperties.class})
    static class Config {
        @Bean
        ObjectMapper mapper() {
            return new ObjectMapper().findAndRegisterModules();
        }
    }

    @RestController
    static class Endpoint {
        @PostMapping("/test/idempotent")
        @IdempotentOperation("test-operation")
        public String mutate() {
            return "created";
        }
    }

    @BeforeEach
    void setUp() {
        Filter security = context.getBean("springSecurityFilterChain", Filter.class);
        List<Filter> filters = new ArrayList<>(List.of(idempotency, security));
        // Reproduce servlet registration order instead of pre-populating SecurityContext in the test.
        filters.sort(Comparator.comparingInt(filter -> filter == security
                ? new SecurityFilterProperties().getOrder()
                : OrderUtils.getOrder(filter.getClass(), Integer.MAX_VALUE)));
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(filters.toArray(Filter[]::new))
                .build();
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void bearerAuthenticationRunsBeforeIdempotencyClaim() throws Exception {
        when(decoder.decode("valid-token"))
                .thenReturn(Jwt.withTokenValue("valid-token")
                        .header("alg", "RS256")
                        .subject("actor-1")
                        .build());
        when(store.claim(any(), any(), any()))
                .thenReturn(new IdempotencyStore.Claim(IdempotencyStore.Status.ACQUIRED, null, null, null));
        mvc.perform(post("/test/idempotent")
                        .header("Authorization", "Bearer valid-token")
                        .header("Idempotency-Key", "key-1")
                        .contentType("application/json")
                        .content("{}"))
                .andExpect(status().isOk());
        verify(store)
                .claim(
                        eq(new IdempotencyScope("test-operation", "actor:actor-1", new IdempotencyKey("key-1"))),
                        any(),
                        any());
    }

    @Test
    void unauthenticatedRequestNeverClaimsAKey() throws Exception {
        mvc.perform(post("/test/idempotent").header("Idempotency-Key", "key-1")).andExpect(status().isUnauthorized());
        verifyNoInteractions(store);
    }

    @Test
    void anonymousSecurityTokenIsNotAnAuthenticatedActor() {
        SecurityContextHolder.getContext()
                .setAuthentication(new AnonymousAuthenticationToken(
                        "key", "anonymousUser", List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS"))));
        var actor = new SpringSecurityCurrentActorProvider().current();
        assertThat(actor.authenticated()).isFalse();
        assertThat(actor.id()).isNull();
    }
}
