package com.tutornet.marketplace.adapter.in.web;

import com.tutornet.marketplace.domain.DomainException;
import com.tutornet.marketplace.application.usecase.MatchingDependencyUnavailableException;
import com.tutornet.marketplace.platform.web.error.ApiProblemFactory;
import com.tutornet.marketplace.platform.web.error.FieldViolation;
import com.tutornet.marketplace.platform.web.error.InfrastructureException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Locale;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Business errors as RFC 9457 problems; same status mapping as profile-service. Runs before the global one. */
@RestControllerAdvice
@Order(-10)
public class MarketplaceExceptionHandler {

    private final ApiProblemFactory problems;

    public MarketplaceExceptionHandler(ApiProblemFactory problems) {
        this.problems = problems;
    }

    @ExceptionHandler(DomainException.class)
    ResponseEntity<ProblemDetail> domain(DomainException e, HttpServletRequest request) {
        HttpStatus status =
                switch (e.code()) {
                    case "RESOURCE_NOT_FOUND" -> HttpStatus.NOT_FOUND;
                    case "FORBIDDEN" -> HttpStatus.FORBIDDEN;
                    case "INVALID_STATE", "DUPLICATE" -> HttpStatus.CONFLICT;
                    case "DEPENDENCY_UNAVAILABLE" -> HttpStatus.SERVICE_UNAVAILABLE;
                    default -> HttpStatus.UNPROCESSABLE_CONTENT;
                };
        return problem(status, e.code(), e.getMessage(), e.field(), request);
    }

    @ExceptionHandler(MatchingDependencyUnavailableException.class)
    ResponseEntity<ProblemDetail> matchingDependency(
            MatchingDependencyUnavailableException e, HttpServletRequest request) {
        return problem(
                HttpStatus.SERVICE_UNAVAILABLE,
                "DEPENDENCY_UNAVAILABLE",
                e.getMessage(),
                null,
                request);
    }

    // Backstop for races the use cases cannot see, e.g. two identical offers submitted at once.
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ProblemDetail> conflict(DataIntegrityViolationException e, HttpServletRequest request) {
        return problem(HttpStatus.CONFLICT, "CONFLICT", "The request conflicts with existing data", null, request);
    }

    @ExceptionHandler(InfrastructureException.class)
    ResponseEntity<ProblemDetail> infrastructure(InfrastructureException e, HttpServletRequest request) {
        return problem(
                HttpStatus.SERVICE_UNAVAILABLE,
                "DEPENDENCY_UNAVAILABLE",
                "Skill validation is temporarily unavailable",
                null,
                request);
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
