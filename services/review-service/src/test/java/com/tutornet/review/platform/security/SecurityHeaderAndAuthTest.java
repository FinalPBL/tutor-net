package com.tutornet.review.platform.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.review.platform.configuration.SecurityProperties;
import com.tutornet.review.platform.web.error.ApiProblemFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.cors.CorsConfigurationSource;

@SpringBootTest(
        classes = {
            SecurityConfiguration.class,
            RestAuthenticationEntryPoint.class,
            RestAccessDeniedHandler.class,
            RestSecurityErrorWriter.class,
            ApiProblemFactory.class,
            SecurityHeaderAndAuthTest.TestConfig.class,
            SecurityHeaderAndAuthTest.ProtectedTestEndpoint.class
        },
        properties = {"platform.security.mode=JWT", "platform.security.jwt-issuer-uri=http://localhost/issuer"})
class SecurityHeaderAndAuthTest {

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @TestConfiguration
    @EnableWebSecurity
    @EnableConfigurationProperties(SecurityProperties.class)
    static class TestConfig {
        @Bean
        @SuppressWarnings("removal")
        public ObjectMapper objectMapper() {
            return org.springframework.http.converter.json.Jackson2ObjectMapperBuilder.json()
                    .build();
        }
    }

    @RestController
    static class ProtectedTestEndpoint {
        @GetMapping("/api/v1/protected-endpoint")
        public String protectedEndpoint() {
            return "ok";
        }
    }

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private CorsConfigurationSource corsConfigurationSource;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    @Test
    void unauthenticatedAccessToProtectedEndpointReturns401WithWwwAuthenticateHeaderAndProblemDetail()
            throws Exception {
        mockMvc.perform(get("/api/v1/protected-endpoint").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.type").value("urn:company:problem:unauthorized"))
                .andExpect(jsonPath("$.title").value("Authentication required"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.requestId").exists());
    }

    @Test
    void corsExposesReviewPaginationHeadersToBrowserClients() {
        var cors = corsConfigurationSource.getCorsConfiguration(new MockHttpServletRequest());

        assertThat(cors.getExposedHeaders()).contains("X-Page", "X-Size", "X-Has-Next");
    }
}
