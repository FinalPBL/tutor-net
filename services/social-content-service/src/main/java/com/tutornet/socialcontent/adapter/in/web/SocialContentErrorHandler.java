package com.tutornet.socialcontent.adapter.in.web;

import com.tutornet.socialcontent.application.usecase.SocialContentFailure;
import com.tutornet.socialcontent.platform.web.error.ApiProblemFactory;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice(assignableTypes = SocialContentController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SocialContentErrorHandler {
    private final ApiProblemFactory problems;

    public SocialContentErrorHandler(ApiProblemFactory problems) {
        this.problems = problems;
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ProblemDetail> handleRequestFailure(ResponseStatusException exception, HttpServletRequest request) {
        return problem(exception.getStatusCode(), exception.getReason(), request);
    }

    @ExceptionHandler(SocialContentFailure.class)
    ResponseEntity<ProblemDetail> handleDomainFailure(SocialContentFailure exception, HttpServletRequest request) {
        return problem(HttpStatusCode.valueOf(exception.status()), exception.getMessage(), request);
    }

    private ResponseEntity<ProblemDetail> problem(HttpStatusCode status, String detail, HttpServletRequest request) {
        String safeDetail = detail == null ? "The request could not be completed." : detail;
        return ResponseEntity.status(status)
                .body(problems.create(
                        status,
                        "social-content-request-failed",
                        "Request failed",
                        safeDetail,
                        "SOCIAL_CONTENT_REQUEST_FAILED",
                        request));
    }
}
