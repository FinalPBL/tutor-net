package com.tutornet.skill.platform.web.error;

import com.tutornet.skill.application.ConflictException;
import com.tutornet.skill.application.port.in.TutorCapabilityServicePort.WriteDeniedException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.BindException;
import org.springframework.validation.BindingResult;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {
    private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private final ApiProblemFactory problems;

    public GlobalExceptionHandler(ApiProblemFactory problems) {
        this.problems = problems;
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest webRequest) {
        HttpServletRequest request = ((ServletWebRequest) webRequest).getRequest();
        return createBindingResultProblem(ex.getBindingResult(), request);
    }

    @ExceptionHandler(BindException.class)
    ResponseEntity<Object> handleBindException(BindException ex, HttpServletRequest request) {
        return createBindingResultProblem(ex.getBindingResult(), request);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException ex, HttpHeaders headers, HttpStatusCode status, WebRequest webRequest) {
        HttpServletRequest request = ((ServletWebRequest) webRequest).getRequest();
        ProblemDetail problem = problems.create(
                HttpStatus.BAD_REQUEST,
                "validation-error",
                "Request validation failed",
                "One or more request fields are invalid.",
                "VALIDATION_ERROR",
                request);

        List<FieldViolation> errors = new ArrayList<>();
        ex.getParameterValidationResults().forEach(result -> {
            String paramName = result.getMethodParameter().getParameterName();
            result.getResolvableErrors().forEach(error -> {
                String name = paramName != null ? paramName : "";
                String code = "INVALID";
                if (error instanceof org.springframework.validation.FieldError fe) {
                    name = fe.getField();
                    code = fe.getCode() != null ? fe.getCode() : "INVALID";
                } else if (error.getCodes() != null && error.getCodes().length > 0) {
                    code = error.getCodes()[0];
                }
                errors.add(new FieldViolation(name, code, error.getDefaultMessage()));
            });
        });
        problem.setProperty("errors", errors);
        return ResponseEntity.badRequest().body(problem);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex, HttpHeaders headers, HttpStatusCode status, WebRequest webRequest) {
        HttpServletRequest request = ((ServletWebRequest) webRequest).getRequest();
        return ResponseEntity.badRequest()
                .body(problems.create(
                        HttpStatus.BAD_REQUEST,
                        "malformed-json",
                        "Malformed request",
                        "Malformed JSON request payload",
                        "MALFORMED_JSON",
                        request));
    }

    @Override
    protected ResponseEntity<Object> handleNoResourceFoundException(
            NoResourceFoundException ex, HttpHeaders headers, HttpStatusCode status, WebRequest webRequest) {
        HttpServletRequest request = ((ServletWebRequest) webRequest).getRequest();
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(problems.create(
                        HttpStatus.NOT_FOUND,
                        "resource-not-found",
                        "Resource not found",
                        "The requested resource was not found.",
                        "RESOURCE_NOT_FOUND",
                        request));
    }

    @Override
    protected ResponseEntity<Object> handleNoHandlerFoundException(
            NoHandlerFoundException ex, HttpHeaders headers, HttpStatusCode status, WebRequest webRequest) {
        HttpServletRequest request = ((ServletWebRequest) webRequest).getRequest();
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(problems.create(
                        HttpStatus.NOT_FOUND,
                        "resource-not-found",
                        "Resource not found",
                        "The requested resource was not found.",
                        "RESOURCE_NOT_FOUND",
                        request));
    }

    @Override
    protected ResponseEntity<Object> handleHttpRequestMethodNotSupported(
            HttpRequestMethodNotSupportedException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest webRequest) {
        HttpServletRequest request = ((ServletWebRequest) webRequest).getRequest();
        HttpHeaders responseHeaders = new HttpHeaders();
        Set<HttpMethod> supportedMethods = ex.getSupportedHttpMethods();
        if (supportedMethods != null && !supportedMethods.isEmpty()) {
            responseHeaders.setAllow(supportedMethods);
        }
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .headers(responseHeaders)
                .body(problems.create(
                        HttpStatus.METHOD_NOT_ALLOWED,
                        "method-not-allowed",
                        "Method not allowed",
                        "The HTTP method is not supported by this endpoint.",
                        "METHOD_NOT_ALLOWED",
                        request));
    }

    @Override
    protected ResponseEntity<Object> handleHttpMediaTypeNotSupported(
            HttpMediaTypeNotSupportedException ex, HttpHeaders headers, HttpStatusCode status, WebRequest webRequest) {
        HttpServletRequest request = ((ServletWebRequest) webRequest).getRequest();
        return ResponseEntity.status(HttpStatus.UNSUPPORTED_MEDIA_TYPE)
                .body(problems.create(
                        HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                        "unsupported-media-type",
                        "Unsupported media type",
                        "Use a media type supported by this endpoint.",
                        "UNSUPPORTED_MEDIA_TYPE",
                        request));
    }

    @Override
    protected ResponseEntity<Object> handleMissingServletRequestParameter(
            MissingServletRequestParameterException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest webRequest) {
        HttpServletRequest request = ((ServletWebRequest) webRequest).getRequest();
        return ResponseEntity.badRequest()
                .body(problems.create(
                        HttpStatus.BAD_REQUEST,
                        "missing-parameter",
                        "Missing parameter",
                        "A required request parameter is missing.",
                        "MISSING_PARAMETER",
                        request));
    }

    @Override
    protected ResponseEntity<Object> handleTypeMismatch(
            TypeMismatchException ex, HttpHeaders headers, HttpStatusCode status, WebRequest webRequest) {
        HttpServletRequest request = ((ServletWebRequest) webRequest).getRequest();
        return ResponseEntity.badRequest()
                .body(problems.create(
                        HttpStatus.BAD_REQUEST,
                        "invalid-request-value",
                        "Invalid request value",
                        "One or more path or query values are invalid.",
                        "INVALID_REQUEST_VALUE",
                        request));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<ProblemDetail> invalidValue(ConstraintViolationException ex, HttpServletRequest request) {
        return ResponseEntity.badRequest()
                .body(problems.create(
                        HttpStatus.BAD_REQUEST,
                        "invalid-request-value",
                        "Invalid request value",
                        "One or more path or query values are invalid.",
                        "INVALID_REQUEST_VALUE",
                        request));
    }

    @ExceptionHandler(PreconditionRequiredException.class)
    ResponseEntity<ProblemDetail> preconditionRequired(PreconditionRequiredException ex, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.PRECONDITION_REQUIRED)
                .body(problems.create(
                        HttpStatus.PRECONDITION_REQUIRED,
                        "precondition-required",
                        "Precondition required",
                        "This operation requires an If-Match header.",
                        "PRECONDITION_REQUIRED",
                        request));
    }

    @ExceptionHandler({PreconditionFailedException.class, OptimisticLockingFailureException.class})
    ResponseEntity<ProblemDetail> preconditionFailed(Exception ex, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.PRECONDITION_FAILED)
                .body(problems.create(
                        HttpStatus.PRECONDITION_FAILED,
                        "precondition-failed",
                        "Precondition failed",
                        "The resource changed after it was read. Reload and retry.",
                        "PRECONDITION_FAILED",
                        request));
    }

    @ExceptionHandler(InvalidEtagException.class)
    ResponseEntity<ProblemDetail> invalidEtag(InvalidEtagException ex, HttpServletRequest request) {
        return ResponseEntity.badRequest()
                .body(problems.create(
                        HttpStatus.BAD_REQUEST,
                        "invalid-etag",
                        "Invalid ETag",
                        ex.getMessage(),
                        "INVALID_ETAG",
                        request));
    }

    @ExceptionHandler({AccessDeniedException.class, WriteDeniedException.class})
    ResponseEntity<ProblemDetail> accessDenied(HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(problems.create(
                        HttpStatus.FORBIDDEN, "forbidden", "Access denied", "Access is denied.", "FORBIDDEN", request));
    }

    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<ProblemDetail> unauthenticated(AuthenticationException ex, HttpServletRequest request) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .headers(headers)
                .body(problems.create(
                        HttpStatus.UNAUTHORIZED,
                        "unauthorized",
                        "Authentication required",
                        "Authentication is required to access this resource.",
                        "UNAUTHORIZED",
                        request));
    }

    @ExceptionHandler(NoSuchElementException.class)
    ResponseEntity<ProblemDetail> notFound(NoSuchElementException ex, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(problems.create(
                        HttpStatus.NOT_FOUND,
                        "resource-not-found",
                        "Resource not found",
                        ex.getMessage() != null ? ex.getMessage() : "The requested resource was not found.",
                        "RESOURCE_NOT_FOUND",
                        request));
    }

    @ExceptionHandler(ConflictException.class)
    ResponseEntity<ProblemDetail> conflict(ConflictException ex, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(problems.create(
                        HttpStatus.CONFLICT, "conflict", "Conflict", ex.getMessage(), "CONFLICT", request));
    }

    // Two concurrent creates can both pass the existence check; the unique constraint catches the second one.
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ProblemDetail> dataConflict(DataIntegrityViolationException ex, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(problems.create(
                        HttpStatus.CONFLICT,
                        "conflict",
                        "Conflict",
                        "The request conflicts with existing data.",
                        "CONFLICT",
                        request));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ProblemDetail> badRequest(IllegalArgumentException ex, HttpServletRequest request) {
        return ResponseEntity.badRequest()
                .body(problems.create(
                        HttpStatus.BAD_REQUEST,
                        "bad-request",
                        "Invalid request",
                        ex.getMessage() != null ? ex.getMessage() : "The request contains invalid parameters.",
                        "BAD_REQUEST",
                        request));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> unexpected(Exception ex, HttpServletRequest request) {
        LOG.error("Unhandled API exception", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(problems.create(
                        HttpStatus.INTERNAL_SERVER_ERROR,
                        "internal-error",
                        "Internal server error",
                        "An unexpected error occurred.",
                        "INTERNAL_ERROR",
                        request));
    }

    private ResponseEntity<Object> createBindingResultProblem(BindingResult bindingResult, HttpServletRequest request) {
        ProblemDetail problem = problems.create(
                HttpStatus.BAD_REQUEST,
                "validation-error",
                "Request validation failed",
                "One or more request fields are invalid.",
                "VALIDATION_ERROR",
                request);
        List<FieldViolation> errors = bindingResult.getFieldErrors().stream()
                .map(error -> new FieldViolation(
                        error.getField(),
                        error.getCode() == null ? "INVALID" : error.getCode(),
                        error.getDefaultMessage()))
                .toList();
        problem.setProperty("errors", errors);
        return ResponseEntity.badRequest().body(problem);
    }
}
