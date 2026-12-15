package com.tutornet.aimatching.platform.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.aimatching.platform.web.error.ApiProblemFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;

class RestSecurityErrorWriterTest {

    private RestSecurityErrorWriter writer;
    private RestAuthenticationEntryPoint entryPoint;

    @BeforeEach
    @SuppressWarnings("removal")
    void setUp() {
        ObjectMapper objectMapper = org.springframework.http.converter.json.Jackson2ObjectMapperBuilder.json()
                .build();
        ApiProblemFactory problems = new ApiProblemFactory();
        writer = new RestSecurityErrorWriter(objectMapper, problems);
        entryPoint = new RestAuthenticationEntryPoint(writer);
    }

    @Test
    void writeUnauthorizedSetsWwwAuthenticateHeaderAndProblemDetailBody() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/protected");
        MockHttpServletResponse response = new MockHttpServletResponse();

        writer.write(
                request, response, HttpStatus.UNAUTHORIZED, "unauthorized", "Authentication required", "UNAUTHORIZED");

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getHeader(HttpHeaders.CACHE_CONTROL)).isEqualTo("no-store");
        assertThat(response.getHeader(HttpHeaders.WWW_AUTHENTICATE)).isEqualTo("Bearer");
        assertThat(response.getContentType()).isEqualTo("application/problem+json");
        String content = response.getContentAsString();
        assertThat(content).contains("urn:company:problem:unauthorized");
        assertThat(content).contains("Authentication required");
        assertThat(content).contains("UNAUTHORIZED");
    }

    @Test
    void entryPointCommenceSetsWwwAuthenticateHeaderAndProblemDetailBody() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/protected");
        MockHttpServletResponse response = new MockHttpServletResponse();

        entryPoint.commence(request, response, new BadCredentialsException("Invalid token"));

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getHeader(HttpHeaders.CACHE_CONTROL)).isEqualTo("no-store");
        assertThat(response.getHeader(HttpHeaders.WWW_AUTHENTICATE)).isEqualTo("Bearer");
        assertThat(response.getContentType()).isEqualTo("application/problem+json");
        String content = response.getContentAsString();
        assertThat(content).contains("urn:company:problem:unauthorized");
        assertThat(content).contains("Authentication required");
        assertThat(content).contains("UNAUTHORIZED");
    }

    @Test
    void accessDeniedHandlerReturns403WithNoStore() throws Exception {
        var request = new MockHttpServletRequest("POST", "/api/v1/ai/assistant/tutor-recommendations");
        var response = new MockHttpServletResponse();

        new RestAccessDeniedHandler(writer).handle(request, response, new AccessDeniedException("Denied"));

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getHeader(HttpHeaders.CACHE_CONTROL)).isEqualTo("no-store");
        assertThat(response.getHeader(HttpHeaders.WWW_AUTHENTICATE)).isNull();
        assertThat(response.getContentAsString()).contains("FORBIDDEN");
    }
}
