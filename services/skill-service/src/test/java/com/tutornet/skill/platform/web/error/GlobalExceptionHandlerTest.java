package com.tutornet.skill.platform.web.error;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tutornet.skill.application.ConflictException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.FieldError;
import org.springframework.validation.method.MethodValidationResult;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

class GlobalExceptionHandlerTest {
    private GlobalExceptionHandler handler;
    private MockMvc mockMvc;

    static class TestDto {
        @NotNull(message = "name must not be null")
        private String name;

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }
    }

    @RestController
    static class TestErrorEndpoint {
        @PostMapping(value = "/test/validation", consumes = MediaType.APPLICATION_JSON_VALUE)
        public void validate(@Valid @RequestBody TestDto dto) {}

        @GetMapping("/test/type-mismatch/{id}")
        public void typeMismatch(@PathVariable Long id) {}

        @GetMapping("/test/no-resource")
        public void noResource() throws NoResourceFoundException {
            throw new NoResourceFoundException(HttpMethod.GET, "/test/no-resource", "/test/no-resource");
        }

        @GetMapping("/test/precondition-failed")
        public void preconditionFailed() {
            throw new PreconditionFailedException("Resource modified");
        }

        @GetMapping("/test/precondition-required")
        public void preconditionRequired() {
            throw new PreconditionRequiredException("Header missing");
        }

        @GetMapping("/test/conflict")
        public void conflict() {
            throw new ConflictException("Subject with code 'MATH' already exists");
        }

        @GetMapping("/test/unique-violation")
        public void uniqueViolation() {
            throw new DataIntegrityViolationException(
                    "duplicate key value violates unique constraint subjects_code_key");
        }

        @GetMapping("/test/unexpected")
        public void unexpected() {
            throw new RuntimeException("SQL syntax error: SELECT * FROM secret_users WHERE password='123'");
        }
    }

    @BeforeEach
    void setUp() {
        handler = new GlobalExceptionHandler(new ApiProblemFactory());
        mockMvc = MockMvcBuilders.standaloneSetup(new TestErrorEndpoint())
                .setControllerAdvice(handler)
                .build();
    }

    @Test
    void handlesUnexpectedExceptionWithGenericProblemDetail() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/test");
        ResponseEntity<ProblemDetail> response = handler.unexpected(new RuntimeException("database timeout"), request);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getTitle()).isEqualTo("Internal server error");
        assertThat(response.getBody().getDetail()).isEqualTo("An unexpected error occurred.");
        assertThat(response.getBody().getProperties()).containsKey("code");
        assertThat(response.getBody().getProperties().get("code")).isEqualTo("INTERNAL_ERROR");
        assertThat(response.getBody().getProperties()).containsKey("timestamp");
        assertThat(response.getBody().getProperties()).containsKey("requestId");
    }

    @Test
    void testMethodArgumentNotValidException() throws Exception {
        mockMvc.perform(post("/test/validation")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("urn:company:problem:validation-error"))
                .andExpect(jsonPath("$.title").value("Request validation failed"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value("name"))
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.requestId").exists());
    }

    @Test
    void testHandlerMethodValidationException() throws Exception {
        MethodParameter methodParameter =
                new MethodParameter(TestErrorEndpoint.class.getMethod("typeMismatch", Long.class), 0);
        FieldError fieldError = new FieldError("object", "name", "must not be blank");
        ParameterValidationResult pvr =
                new ParameterValidationResult(methodParameter, "val", List.of(fieldError), null, null, null, null);
        HandlerMethodValidationException ex = new HandlerMethodValidationException(new MethodValidationResult() {
            @Override
            public Object getTarget() {
                return null;
            }

            @Override
            public java.lang.reflect.Method getMethod() {
                return methodParameter.getMethod();
            }

            @Override
            public boolean isForReturnValue() {
                return false;
            }

            @Override
            public List<ParameterValidationResult> getParameterValidationResults() {
                return List.of(pvr);
            }

            @Override
            public List<org.springframework.context.MessageSourceResolvable> getCrossParameterValidationResults() {
                return List.of();
            }
        });

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/test/handler-validation");
        ResponseEntity<Object> response = handler.handleHandlerMethodValidationException(
                ex,
                new HttpHeaders(),
                HttpStatus.BAD_REQUEST,
                new org.springframework.web.context.request.ServletWebRequest(request));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        ProblemDetail pd = (ProblemDetail) response.getBody();
        assertThat(pd).isNotNull();
        assertThat(pd.getProperties().get("code")).isEqualTo("VALIDATION_ERROR");
        @SuppressWarnings("unchecked")
        List<FieldViolation> violations =
                (List<FieldViolation>) pd.getProperties().get("errors");
        assertThat(violations).hasSize(1);
        assertThat(violations.get(0).field()).isEqualTo("name");
    }

    @Test
    void testMalformedJson() throws Exception {
        mockMvc.perform(post("/test/validation")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ invalid json }"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("urn:company:problem:malformed-json"))
                .andExpect(jsonPath("$.title").value("Malformed request"))
                .andExpect(jsonPath("$.detail").value("Malformed JSON request payload"))
                .andExpect(jsonPath("$.code").value("MALFORMED_JSON"));
    }

    @Test
    void testInvalidQueryOrPathParameter() throws Exception {
        mockMvc.perform(get("/test/type-mismatch/not-a-number"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("urn:company:problem:invalid-request-value"))
                .andExpect(jsonPath("$.title").value("Invalid request value"))
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST_VALUE"));
    }

    @Test
    void testMissingResource() throws Exception {
        mockMvc.perform(get("/test/no-resource"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.type").value("urn:company:problem:resource-not-found"))
                .andExpect(jsonPath("$.title").value("Resource not found"))
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    }

    @Test
    void testMethodNotAllowed() throws Exception {
        mockMvc.perform(delete("/test/validation"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string(HttpHeaders.ALLOW, containsString("POST")))
                .andExpect(jsonPath("$.type").value("urn:company:problem:method-not-allowed"))
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
    }

    @Test
    void testUnsupportedMediaType() throws Exception {
        mockMvc.perform(post("/test/validation")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("hello"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.type").value("urn:company:problem:unsupported-media-type"))
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));
    }

    @Test
    void testPreconditionFailed() throws Exception {
        mockMvc.perform(get("/test/precondition-failed"))
                .andExpect(status().isPreconditionFailed())
                .andExpect(jsonPath("$.type").value("urn:company:problem:precondition-failed"))
                .andExpect(jsonPath("$.code").value("PRECONDITION_FAILED"));
    }

    @Test
    void testPreconditionRequired() throws Exception {
        mockMvc.perform(get("/test/precondition-required"))
                .andExpect(status().isPreconditionRequired())
                .andExpect(jsonPath("$.type").value("urn:company:problem:precondition-required"))
                .andExpect(jsonPath("$.code").value("PRECONDITION_REQUIRED"));
    }

    @Test
    void testConflictReturns409() throws Exception {
        mockMvc.perform(get("/test/conflict"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"))
                .andExpect(jsonPath("$.detail").value("Subject with code 'MATH' already exists"));
    }

    @Test
    void testUniqueViolationReturns409WithoutLeakingSql() throws Exception {
        mockMvc.perform(get("/test/unique-violation"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"))
                .andExpect(jsonPath("$.detail", not(containsString("subjects_code_key"))));
    }

    @Test
    void testUnexpectedExceptionDoesNotLeakDetails() throws Exception {
        mockMvc.perform(get("/test/unexpected"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.detail").value("An unexpected error occurred."))
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.stackTrace").doesNotExist())
                .andExpect(jsonPath("$.detail", not(containsString("secret_users"))))
                .andExpect(jsonPath("$.detail", not(containsString("SQL"))));
    }
}
