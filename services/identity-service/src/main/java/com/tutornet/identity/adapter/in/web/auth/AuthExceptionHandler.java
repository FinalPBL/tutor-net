package com.tutornet.identity.adapter.in.web.auth;

import com.tutornet.identity.application.usecase.AuthFailure;
import com.tutornet.identity.domain.InvalidEmailIdentifierException;
import com.tutornet.identity.domain.InvalidPasswordException;
import com.tutornet.identity.platform.web.error.ApiProblemFactory;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class AuthExceptionHandler {
    private final ApiProblemFactory problems;

    public AuthExceptionHandler(ApiProblemFactory problems) {
        this.problems = problems;
    }

    @ExceptionHandler(com.tutornet.identity.application.usecase.AccountFailure.class)
    ResponseEntity<ProblemDetail> account(
            com.tutornet.identity.application.usecase.AccountFailure e, HttpServletRequest request) {
        HttpStatus status =
                switch (e.code()) {
                    case FORBIDDEN -> HttpStatus.FORBIDDEN;
                    case NOT_FOUND -> HttpStatus.NOT_FOUND;
                    case INVALID_INPUT -> HttpStatus.BAD_REQUEST;
                    case STATE_CONFLICT, LAST_ADMIN -> HttpStatus.CONFLICT;
                };
        return ResponseEntity.status(status)
                .body(problems.create(
                        status,
                        "identity-account",
                        status.getReasonPhrase(),
                        "The account operation could not be completed.",
                        e.code().name(),
                        request));
    }

    @ExceptionHandler(AuthFailure.class)
    ResponseEntity<ProblemDetail> auth(AuthFailure e, HttpServletRequest request) {
        HttpStatus status =
                switch (e.code()) {
                    case EMAIL_EXISTS -> HttpStatus.CONFLICT;
                    case AUTHENTICATION_FAILED -> HttpStatus.UNAUTHORIZED;
                    case INVALID_TOKEN -> HttpStatus.BAD_REQUEST;
                    case MAIL_UNAVAILABLE, GOOGLE_UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
                    case RATE_LIMITED -> HttpStatus.TOO_MANY_REQUESTS;
                };
        if (e.code() == AuthFailure.Code.RATE_LIMITED)
            return ResponseEntity.status(status)
                    .header(HttpHeaders.RETRY_AFTER, Long.toString(e.retryAfterSeconds()))
                    .body(problems.create(
                            status,
                            "authentication-rate-limited",
                            "Too many authentication attempts",
                            "Too many wrong current-password attempts.",
                            "AUTH_RATE_LIMITED",
                            request));
        // Refresh is an authentication operation; action-token failures are invalid requests.
        if (e.code() == AuthFailure.Code.INVALID_TOKEN
                && request.getRequestURI().endsWith("/refresh")) status = HttpStatus.UNAUTHORIZED;
        return ResponseEntity.status(status)
                .body(problems.create(
                        status,
                        "identity-auth",
                        status.getReasonPhrase(),
                        "The authentication request could not be completed.",
                        e.code().name(),
                        request));
    }

    @ExceptionHandler({InvalidEmailIdentifierException.class, InvalidPasswordException.class})
    ResponseEntity<ProblemDetail> invalid(RuntimeException e, HttpServletRequest request) {
        return ResponseEntity.badRequest()
                .body(problems.create(
                        HttpStatus.BAD_REQUEST,
                        "invalid-credentials",
                        "Invalid input",
                        "Email or password does not satisfy the documented policy.",
                        "INVALID_INPUT",
                        request));
    }
}
