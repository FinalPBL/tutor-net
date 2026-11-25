package com.tutornet.socialcontent.platform.web.error;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutornet.socialcontent.platform.context.RequestContext;
import com.tutornet.socialcontent.platform.context.RequestContextHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.mock.web.MockHttpServletRequest;

class ApiProblemFactoryTest {

    private ApiProblemFactory factory;

    @BeforeEach
    void setUp() {
        factory = new ApiProblemFactory();
        RequestContextHolder.clear();
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.clear();
    }

    @Test
    void usesValidRequestIdFromHeaderWhenRequestContextIsMissing() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Request-Id", "valid-req-id_123:abc.xyz");

        ProblemDetail problem = factory.create(
                HttpStatus.BAD_REQUEST, "bad-request", "Bad Request", "Invalid input", "INVALID_INPUT", request);

        assertThat(problem.getProperties()).containsEntry("requestId", "valid-req-id_123:abc.xyz");
    }

    @Test
    void fallbacksToUuidWhenRequestIdHeaderIsInvalidOrUnsafe() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Request-Id", "<script>alert('xss')</script>");

        ProblemDetail problem = factory.create(
                HttpStatus.BAD_REQUEST, "bad-request", "Bad Request", "Invalid input", "INVALID_INPUT", request);

        String requestId = (String) problem.getProperties().get("requestId");
        assertThat(requestId).isNotEqualTo("<script>alert('xss')</script>");
        assertThat(requestId).matches("^[0-9a-fA-F-]{36}$");
    }

    @Test
    void fallbacksToUuidWhenRequestIdHeaderExceedsMaxLength() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        String longId = "a".repeat(129);
        request.addHeader("X-Request-Id", longId);

        ProblemDetail problem = factory.create(
                HttpStatus.BAD_REQUEST, "bad-request", "Bad Request", "Invalid input", "INVALID_INPUT", request);

        String requestId = (String) problem.getProperties().get("requestId");
        assertThat(requestId).isNotEqualTo(longId);
        assertThat(requestId).matches("^[0-9a-fA-F-]{36}$");
    }

    @Test
    void respectsMax128LengthValidRequestId() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        String valid128 = "a".repeat(128);
        request.addHeader("X-Request-Id", valid128);

        ProblemDetail problem = factory.create(
                HttpStatus.BAD_REQUEST, "bad-request", "Bad Request", "Invalid input", "INVALID_INPUT", request);

        assertThat(problem.getProperties()).containsEntry("requestId", valid128);
    }

    @Test
    void usesRequestContextWhenPresent() {
        RequestContext context = new RequestContext("ctx-req-1", "ctx-corr-1", "trace-1", "span-1", "actor-1", "en");
        RequestContextHolder.set(context);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Request-Id", "header-req-id");

        ProblemDetail problem = factory.create(
                HttpStatus.BAD_REQUEST, "bad-request", "Bad Request", "Invalid input", "INVALID_INPUT", request);

        assertThat(problem.getProperties()).containsEntry("requestId", "ctx-req-1");
    }
}
