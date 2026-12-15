package com.tutornet.socialcontent.platform.security;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.socialcontent.platform.configuration.SecurityProperties;
import com.tutornet.socialcontent.platform.web.error.ApiProblemFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;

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
        properties = {
            "platform.security.mode=JWT",
            "platform.security.jwt-issuer-uri=http://localhost/issuer",
            "platform.security.jwt-jwk-set-uri=http://localhost/issuer/jwks",
            "platform.security.jwt-audience=tutornet-api"
        })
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

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    @Test
    void hiddenPostPreferencesRequireAuthenticationDespitePublicPostReads() throws Exception {
        mockMvc.perform(get("/api/v1/posts/hidden"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"));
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
}
