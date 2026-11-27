package com.tutornet.socialcontent.adapter.in.web.clientlog;

import com.tutornet.socialcontent.platform.clientlog.ClientLogBatchRequest;
import com.tutornet.socialcontent.platform.clientlog.ClientLogIngestionService;
import com.tutornet.socialcontent.platform.clientlog.ClientLogRateLimiter;
import com.tutornet.socialcontent.platform.configuration.ObservabilityProperties;
import com.tutornet.socialcontent.platform.context.RequestContext;
import com.tutornet.socialcontent.platform.context.RequestContextHolder;
import com.tutornet.socialcontent.platform.security.CurrentActorProvider;
import com.tutornet.socialcontent.platform.web.error.ApiProblemFactory;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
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
    private final CurrentActorProvider actorProvider;

    public ClientLogController(
            ClientLogIngestionService service,
            ObservabilityProperties properties,
            ClientLogRateLimiter rateLimiter,
            ApiProblemFactory problemFactory,
            CurrentActorProvider actorProvider) {
        this.service = service;
        this.properties = properties;
        this.rateLimiter = rateLimiter;
        this.problemFactory = problemFactory;
        this.actorProvider = actorProvider;
    }

    @PostMapping("/batch")
    public ResponseEntity<?> ingest(@Valid @RequestBody ClientLogBatchRequest batch, HttpServletRequest request) {
        String clientIp = resolveClientIp(request);
        String actorId = resolveActorId();

        if (rateLimiter != null && !rateLimiter.tryAcquire(clientIp, actorId)) {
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
        if (request == null) return null;
        String remoteAddr = request.getRemoteAddr();
        return (remoteAddr != null && !remoteAddr.isBlank()) ? remoteAddr : null;
    }

    private String resolveActorId() {
        if (actorProvider != null) {
            var actor = actorProvider.current();
            if (actor != null && actor.authenticated()) {
                return actor.id();
            }
        }
        return RequestContextHolder.current().map(RequestContext::actorId).orElse(null);
    }
}
