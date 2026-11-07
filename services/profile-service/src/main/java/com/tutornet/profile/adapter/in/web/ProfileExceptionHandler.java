package com.tutornet.profile.adapter.in.web;

import com.tutornet.profile.application.error.ApiException;
import com.tutornet.profile.domain.shared.DomainException;
import com.tutornet.profile.platform.web.error.ApiProblemFactory;
import com.tutornet.profile.platform.web.error.FieldViolation;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import org.springframework.core.annotation.Order;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestControllerAdvice
@Order(-10)
public class ProfileExceptionHandler {
    private final ApiProblemFactory factory;

    public ProfileExceptionHandler(ApiProblemFactory factory) {
        this.factory = factory;
    }

    @ExceptionHandler(org.springframework.web.multipart.MaxUploadSizeExceededException.class)
    ResponseEntity<ProblemDetail> oversized(
            org.springframework.web.multipart.MaxUploadSizeExceededException e, HttpServletRequest r) {
        return problem(413, "FILE_TOO_LARGE", "File exceeds the upload limit", "file", r);
    }

    @ExceptionHandler(ApiException.class)
    ResponseEntity<ProblemDetail> api(ApiException e, HttpServletRequest r) {
        return problem(e.status, e.code, e.getMessage(), e.field, r);
    }

    @ExceptionHandler(DomainException.class)
    ResponseEntity<ProblemDetail> domain(DomainException e, HttpServletRequest r) {
        int status =
                switch (e.code()) {
                    case "RESOURCE_NOT_FOUND" -> 404;
                    case "INVALID_STATE", "TUTOR_NOT_READY", "PROFILE_NOT_READY" -> 409;
                    default -> 422;
                };
        return problem(status, e.code(), e.getMessage(), e.field(), r);
    }

    private ResponseEntity<ProblemDetail> problem(
            int status, String code, String message, String field, HttpServletRequest r) {
        var p = factory.create(
                HttpStatusCode.valueOf(status),
                code.toLowerCase(Locale.ROOT).replace('_', '-'),
                HttpStatus.valueOf(status).getReasonPhrase(),
                message,
                code,
                r);
        if (field != null) p.setProperty("fieldErrors", List.of(new FieldViolation(field, code, message)));
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(p);
    }
}
