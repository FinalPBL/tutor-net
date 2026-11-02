package com.tutornet.socialcontent.adapter.in.web;

import com.tutornet.socialcontent.application.usecase.SocialContentException;
import com.tutornet.socialcontent.platform.web.error.ApiProblemFactory;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class SocialContentExceptionHandler {
    private final ApiProblemFactory problems;

    public SocialContentExceptionHandler(ApiProblemFactory problems) {
        this.problems = problems;
    }

    @ExceptionHandler(SocialContentException.class)
    ResponseEntity<ProblemDetail> handle(SocialContentException ex, HttpServletRequest request) {
        var status = HttpStatusCode.valueOf(ex.status());
        return ResponseEntity.status(status)
                .body(problems.create(status, ex.code().toLowerCase(), ex.code(), ex.getMessage(), ex.code(), request));
    }
}
