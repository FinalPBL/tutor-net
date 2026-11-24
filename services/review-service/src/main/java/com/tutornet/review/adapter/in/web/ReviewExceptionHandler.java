package com.tutornet.review.adapter.in.web;

import com.tutornet.review.domain.ReviewFailure;
import com.tutornet.review.platform.web.error.ApiProblemFactory;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.annotation.Order;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestControllerAdvice
@Order(-10)
public class ReviewExceptionHandler {
    private final ApiProblemFactory problems;

    public ReviewExceptionHandler(ApiProblemFactory problems) {
        this.problems = problems;
    }

    @ExceptionHandler(ReviewFailure.class)
    public ProblemDetail handle(ReviewFailure e, HttpServletRequest request) {
        var status =
                switch (e.kind()) {
                    case UNAUTHENTICATED -> HttpStatus.UNAUTHORIZED;
                    case FORBIDDEN -> HttpStatus.FORBIDDEN;
                    case NOT_FOUND -> HttpStatus.NOT_FOUND;
                    case DUPLICATE -> HttpStatus.CONFLICT;
                    case DEPENDENCY_UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
                    case INVALID -> HttpStatus.BAD_REQUEST;
                };
        return problems.create(
                status, "review", status.getReasonPhrase(), e.getMessage(), "REVIEW_" + e.kind(), request);
    }
}
