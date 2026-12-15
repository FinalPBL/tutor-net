package com.tutornet.aimatching.platform.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.aimatching.platform.web.error.ApiProblemFactory;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class RestSecurityErrorWriter {
    private final ObjectMapper objectMapper;
    private final ApiProblemFactory problems;

    public RestSecurityErrorWriter(ObjectMapper objectMapper, ApiProblemFactory problems) {
        this.objectMapper = objectMapper;
        this.problems = problems;
    }

    public void write(
            HttpServletRequest request,
            HttpServletResponse response,
            HttpStatus status,
            String type,
            String title,
            String code)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType("application/problem+json");
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        if (status == HttpStatus.UNAUTHORIZED) {
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        }
        objectMapper.writeValue(response.getOutputStream(), problems.create(status, type, title, title, code, request));
    }
}
