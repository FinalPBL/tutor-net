package com.tutornet.notification.adapter.in.web;

import com.tutornet.notification.domain.DomainException;
import com.tutornet.notification.platform.web.error.ApiProblemFactory;
import com.tutornet.notification.platform.web.error.FieldViolation;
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
public class NotificationExceptionHandler {

    private final ApiProblemFactory problems;

    public NotificationExceptionHandler(ApiProblemFactory problems) {
        this.problems = problems;
    }

    @ExceptionHandler(DomainException.class)
    ResponseEntity<ProblemDetail> domain(DomainException e, HttpServletRequest request) {
        HttpStatus status =
                switch (e.code()) {
                    case "RESOURCE_NOT_FOUND" -> HttpStatus.NOT_FOUND;
                    default -> HttpStatus.UNPROCESSABLE_CONTENT;
                };
        return problem(status, e.code(), e.getMessage(), e.field(), request);
    }

    private ResponseEntity<ProblemDetail> problem(
            HttpStatus status, String code, String message, String field, HttpServletRequest request) {
        ProblemDetail p = problems.create(
                status,
                code.toLowerCase(Locale.ROOT).replace('_', '-'),
                status.getReasonPhrase(),
                message,
                code,
                request);
        if (field != null) p.setProperty("fieldErrors", List.of(new FieldViolation(field, code, message)));
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(p);
    }
}
