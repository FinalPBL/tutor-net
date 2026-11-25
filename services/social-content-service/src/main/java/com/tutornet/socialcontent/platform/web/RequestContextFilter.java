package com.tutornet.socialcontent.platform.web;

import com.tutornet.socialcontent.platform.context.RequestContext;
import com.tutornet.socialcontent.platform.context.RequestContextHolder;
import com.tutornet.socialcontent.platform.id.IdGenerator;
import io.micrometer.tracing.Tracer;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Locale;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component("platformRequestContextFilter")
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestContextFilter extends OncePerRequestFilter {
    public static final String REQUEST_ID_HEADER = "X-Request-Id";
    public static final String CORRELATION_ID_HEADER = "X-Correlation-Id";
    private final IdGenerator idGenerator;
    private final ObjectProvider<Tracer> tracerProvider;

    public RequestContextFilter(IdGenerator idGenerator, ObjectProvider<Tracer> tracerProvider) {
        this.idGenerator = idGenerator;
        this.tracerProvider = tracerProvider;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String requestId = safeId(request.getHeader(REQUEST_ID_HEADER));
        if (requestId == null) requestId = idGenerator.nextId().toString();
        String correlationId = safeId(request.getHeader(CORRELATION_ID_HEADER));
        if (correlationId == null) correlationId = requestId;

        Tracer tracer = tracerProvider.getIfAvailable();
        String traceId = tracer != null && tracer.currentSpan() != null
                ? tracer.currentSpan().context().traceId()
                : null;
        String spanId = tracer != null && tracer.currentSpan() != null
                ? tracer.currentSpan().context().spanId()
                : null;
        String locale = request.getLocale() == null
                ? Locale.ROOT.toLanguageTag()
                : request.getLocale().toLanguageTag();
        RequestContext context = new RequestContext(requestId, correlationId, traceId, spanId, null, locale);

        RequestContextHolder.set(context);
        MDC.put("requestId", requestId);
        MDC.put("correlationId", correlationId);
        if (traceId != null) MDC.put("traceId", traceId);
        if (spanId != null) MDC.put("spanId", spanId);
        response.setHeader(REQUEST_ID_HEADER, requestId);
        response.setHeader(CORRELATION_ID_HEADER, correlationId);
        try {
            chain.doFilter(request, response);
        } finally {
            RequestContextHolder.clear();
            MDC.clear();
        }
    }

    private String safeId(String value) {
        if (value == null || value.isBlank() || value.length() > 128) return null;
        return value.matches("[A-Za-z0-9._:-]+") ? value : null;
    }
}
