package com.tutornet.socialgraph.adapter.in.web;

import com.tutornet.socialgraph.domain.SelfFollowException;
import com.tutornet.socialgraph.platform.web.error.ApiProblemFactory;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SocialGraphExceptionHandler {
    private final ApiProblemFactory problems;

    public SocialGraphExceptionHandler(ApiProblemFactory problems) {
        this.problems = problems;
    }

    @ExceptionHandler(SelfFollowException.class)
    ResponseEntity<ProblemDetail> selfFollow(SelfFollowException ex, HttpServletRequest request) {
        return ResponseEntity.badRequest()
                .body(problems.create(
                        HttpStatus.BAD_REQUEST,
                        "invalid-social-relationship",
                        "Invalid social relationship",
                        ex.getMessage(),
                        "SELF_FOLLOW_NOT_ALLOWED",
                        request));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ProblemDetail> invalidRequestValue(IllegalArgumentException ex, HttpServletRequest request) {
        return ResponseEntity.badRequest()
                .body(problems.create(
                        HttpStatus.BAD_REQUEST,
                        "invalid-request-value",
                        "Invalid request value",
                        ex.getMessage(),
                        "INVALID_REQUEST_VALUE",
                        request));
    }
}
