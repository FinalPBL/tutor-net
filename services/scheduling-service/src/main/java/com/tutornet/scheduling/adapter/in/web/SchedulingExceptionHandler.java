package com.tutornet.scheduling.adapter.in.web;

import com.tutornet.scheduling.domain.SchedulingFailure;
import com.tutornet.scheduling.platform.web.error.ApiProblemFactory;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Locale;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
@Order(-10)
public class SchedulingExceptionHandler {
    private final ApiProblemFactory problems;

    public SchedulingExceptionHandler(ApiProblemFactory problems) {
        this.problems = problems;
    }

    @ExceptionHandler(SchedulingFailure.class)
    ResponseEntity<ProblemDetail> scheduling(SchedulingFailure e, HttpServletRequest request) {
        HttpStatus status =
                switch (e.kind()) {
                    case UNAUTHENTICATED -> HttpStatus.UNAUTHORIZED;
                    case FORBIDDEN -> HttpStatus.FORBIDDEN;
                    case NOT_FOUND -> HttpStatus.NOT_FOUND;
                    case CONFLICT -> HttpStatus.CONFLICT;
                    case DEPENDENCY_UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
                    case INVALID -> HttpStatus.BAD_REQUEST;
                };
        ProblemDetail problem = problems.create(
                status,
                e.kind().name().toLowerCase(Locale.ROOT).replace('_', '-'),
                status.getReasonPhrase(),
                e.getMessage(),
                "SCHEDULING_" + e.kind().name(),
                request);
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problem);
    }
}
