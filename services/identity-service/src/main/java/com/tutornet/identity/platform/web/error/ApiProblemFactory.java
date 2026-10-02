package com.tutornet.identity.platform.web.error;

import com.tutornet.identity.platform.context.RequestContext;
import com.tutornet.identity.platform.context.RequestContextHolder;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.time.Clock;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;

@Component
public class ApiProblemFactory {
    private static final Pattern SAFE_REQUEST_ID_PATTERN = Pattern.compile("^[A-Za-z0-9._:-]{1,128}$");

    private final Clock clock;

    @org.springframework.beans.factory.annotation.Autowired
    public ApiProblemFactory(Clock clock) {
        this.clock = clock;
    }

    public ApiProblemFactory() {
        this(Clock.systemUTC());
    }

    public ProblemDetail create(
            HttpStatusCode status, String type, String title, String detail, String code, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create("urn:company:problem:" + type));
        problem.setTitle(title);
        if (request != null && request.getRequestURI() != null) {
            problem.setInstance(URI.create(request.getRequestURI()));
        }
        problem.setProperty("code", code);
        problem.setProperty("timestamp", clock.instant());

        if (RequestContextHolder.current().isPresent()) {
            RequestContext context = RequestContextHolder.current().get();
            problem.setProperty("requestId", context.requestId());
            problem.setProperty("correlationId", context.correlationId());
            if (context.traceId() != null) problem.setProperty("traceId", context.traceId());
        } else {
            String requestId = request != null ? request.getHeader("X-Request-Id") : null;
            if (requestId == null
                    || requestId.isBlank()
                    || !SAFE_REQUEST_ID_PATTERN.matcher(requestId).matches()) {
                requestId = UUID.randomUUID().toString();
            }
            problem.setProperty("requestId", requestId);
        }
        return problem;
    }
}
