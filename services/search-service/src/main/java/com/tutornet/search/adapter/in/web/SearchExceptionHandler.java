package com.tutornet.search.adapter.in.web;

import com.tutornet.search.application.SearchFailure;
import com.tutornet.search.platform.web.error.ApiProblemFactory;
import jakarta.servlet.http.HttpServletRequest;
import java.time.format.DateTimeParseException;
import org.springframework.core.annotation.Order;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestControllerAdvice(assignableTypes = {SearchController.class, RebuildController.class})
@Order(-10)
public class SearchExceptionHandler {
    private final ApiProblemFactory problems;

    public SearchExceptionHandler(ApiProblemFactory problems) {
        this.problems = problems;
    }

    @ExceptionHandler(SearchFailure.class)
    public ResponseEntity<ProblemDetail> failure(SearchFailure e, HttpServletRequest request) {
        return ResponseEntity.status(e.status())
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problems.create(
                        HttpStatusCode.valueOf(e.status()),
                        "search-error",
                        "Search request failed",
                        e.getMessage(),
                        e.code(),
                        request));
    }

    @ExceptionHandler({IllegalArgumentException.class, DateTimeParseException.class})
    public ResponseEntity<ProblemDetail> invalid(RuntimeException e, HttpServletRequest request) {
        return ResponseEntity.badRequest()
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problems.create(
                        HttpStatus.BAD_REQUEST,
                        "validation-error",
                        "Invalid search request",
                        "Check query parameters and ranges",
                        "VALIDATION_ERROR",
                        request));
    }

    @ExceptionHandler({
        org.springframework.dao.DataAccessException.class,
        org.springframework.transaction.TransactionException.class
    })
    public ResponseEntity<ProblemDetail> dependency(RuntimeException e, HttpServletRequest request) {
        return failure(SearchFailure.unavailable("REBUILD_DATABASE_UNAVAILABLE"), request);
    }
}
