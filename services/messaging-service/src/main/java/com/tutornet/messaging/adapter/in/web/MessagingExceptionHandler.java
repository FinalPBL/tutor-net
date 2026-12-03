package com.tutornet.messaging.adapter.in.web;

import com.tutornet.messaging.domain.DomainException;
import com.tutornet.messaging.platform.web.error.ApiProblemFactory;
import com.tutornet.messaging.platform.web.error.FieldViolation;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Locale;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Business errors as RFC 9457 problems; same status mapping as profile-service. Runs before the global one. */
@RestControllerAdvice
@Order(-10)
public class MessagingExceptionHandler {

    private final ApiProblemFactory problems;

    public MessagingExceptionHandler(ApiProblemFactory problems) {
        this.problems = problems;
    }

    @ExceptionHandler(DomainException.class)
    ResponseEntity<ProblemDetail> domain(DomainException e, HttpServletRequest request) {
        String publicCode = "NOT_FOUND".equals(e.code()) ? "RESOURCE_NOT_FOUND" : e.code();
        HttpStatus status =
                switch (e.code()) {
                    case "NOT_FOUND" -> HttpStatus.NOT_FOUND;
                    case "CONFLICT" -> HttpStatus.CONFLICT;
                    case "FORBIDDEN" -> HttpStatus.FORBIDDEN;
                    case "DEPENDENCY_UNAVAILABLE" -> HttpStatus.SERVICE_UNAVAILABLE;
                    default -> HttpStatus.UNPROCESSABLE_CONTENT;
                };
        ProblemDetail p = problems.create(
                status,
                publicCode.toLowerCase(Locale.ROOT).replace('_', '-'),
                status.getReasonPhrase(),
                e.getMessage(),
                publicCode,
                request);
        if (e.field() != null) {
            p.setProperty("fieldErrors", List.of(new FieldViolation(e.field(), publicCode, e.getMessage())));
        }
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(p);
    }
}
