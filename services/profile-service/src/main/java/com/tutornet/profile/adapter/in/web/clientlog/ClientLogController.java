package com.tutornet.profile.adapter.in.web.clientlog;

import com.tutornet.profile.platform.clientlog.ClientLogBatchRequest;
import com.tutornet.profile.platform.clientlog.ClientLogIngestionService;
import com.tutornet.profile.platform.clientlog.ClientLogRateLimiter;
import com.tutornet.profile.platform.configuration.ObservabilityProperties;
import com.tutornet.profile.platform.web.error.ApiProblemFactory;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/client-logs")
@ConditionalOnProperty(prefix = "platform.observability.client-logging", name = "enabled", havingValue = "true")
public class ClientLogController {
    private final ClientLogIngestionService service;
    private final ObservabilityProperties properties;
    private final ClientLogRateLimiter rateLimiter;
    private final ApiProblemFactory problemFactory;

    public ClientLogController(
            ClientLogIngestionService service,
            ObservabilityProperties properties,
            ClientLogRateLimiter rateLimiter,
            ApiProblemFactory problemFactory) {
        this.service = service;
        this.properties = properties;
        this.rateLimiter = rateLimiter;
        this.problemFactory = problemFactory;
    }

    @PostMapping("/batch")
    public ResponseEntity<?> ingest(
            @AuthenticationPrincipal Jwt principal,
            @Valid @RequestBody ClientLogBatchRequest batch,
            HttpServletRequest request) {
        if (principal == null
                || principal.getSubject() == null
                || principal.getSubject().isBlank()) {
            ProblemDetail problem = problemFactory.create(
                    HttpStatus.UNAUTHORIZED,
                    "unauthorized",
                    "Unauthorized",
                    "An authenticated bearer token is required for client log ingestion.",
                    "UNAUTHORIZED",
                    request);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(problem);
        }

        if (!rateLimiter.tryAcquire(resolveClientIp(request), principal.getSubject())) {
            ProblemDetail problem = problemFactory.create(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "too-many-requests",
                    "Too Many Requests",
                    "Rate limit exceeded for client log ingestion",
                    "TOO_MANY_REQUESTS",
                    request);
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(problem);
        }

        if (batch.events().size() > properties.clientLogging().maxBatchSize()) {
            ProblemDetail problem = problemFactory.create(
                    HttpStatus.PAYLOAD_TOO_LARGE,
                    "batch-too-large",
                    "Payload Too Large",
                    "Client-log batch exceeds the configured maximum of "
                            + properties.clientLogging().maxBatchSize()
                            + " events.",
                    "CLIENT_LOG_BATCH_TOO_LARGE",
                    request);
            return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(problem);
        }
        service.ingest(List.copyOf(batch.events()));
        return ResponseEntity.accepted().build();
    }

    private String resolveClientIp(HttpServletRequest request) {
        if (request == null) return "unknown";
        String remoteAddr = request.getRemoteAddr();
        return (remoteAddr != null && !remoteAddr.isBlank()) ? remoteAddr : "unknown";
    }
}
