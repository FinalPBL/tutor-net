package com.company.microservice.platform.security;

import com.company.microservice.platform.web.error.ApiProblemFactory;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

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
        if (status == HttpStatus.UNAUTHORIZED) {
            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        }

        ProblemDetail problem = problems.create(status, type, title, title, code, request);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", problem.getType() == null ? null : problem.getType().toString());
        payload.put("title", problem.getTitle());
        payload.put("status", problem.getStatus());
        payload.put("detail", problem.getDetail());
        URI instance = problem.getInstance();
        payload.put("instance", instance == null ? null : instance.toString());
        if (problem.getProperties() != null) {
            problem.getProperties().forEach((key, value) -> {
                if (value != null) {
                    payload.put(key, value);
                }
            });
        }
        objectMapper.writeValue(response.getOutputStream(), payload);
    }
}
