package com.tutornet.identity.platform.idempotency;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.identity.platform.configuration.IdempotencyProperties;
import com.tutornet.identity.platform.security.CurrentActor;
import com.tutornet.identity.platform.security.CurrentActorProvider;
import com.tutornet.identity.platform.web.error.ApiProblemFactory;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Optional;
import java.util.Set;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.util.FastByteArrayOutputStream;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerExecutionChain;
import org.springframework.web.servlet.HandlerMapping;

/**
 * Explicit, scoped idempotency for annotated MVC mutation operations.
 *
 * <p>Records are namespaced by server-defined operation, trusted caller identity, and client key.
 * The filter buffers only bounded non-multipart request bodies and replays a stored response body/media type.
 */
@Component("platformIdempotencyFilter")
@ConditionalOnProperty(prefix = "platform.idempotency", name = "enabled", havingValue = "true")
// Run inside the authenticated servlet chain, after Spring Security has established the caller.
@Order(Ordered.LOWEST_PRECEDENCE - 10)
public class IdempotencyFilter extends OncePerRequestFilter {
    private static final Set<String> IDEMPOTENT_METHODS = Set.of("POST", "PUT", "PATCH");
    private static final String FINGERPRINT_VERSION = "v1";

    private final IdempotencyStore store;
    private final IdempotencySupport support;
    private final CurrentActorProvider actorProvider;
    private final IdempotencyProperties properties;
    private final ApiProblemFactory problems;
    private final ObjectMapper objectMapper;
    private final java.util.List<HandlerMapping> handlerMappings;

    public IdempotencyFilter(
            IdempotencyStore store,
            IdempotencySupport support,
            CurrentActorProvider actorProvider,
            IdempotencyProperties properties,
            ApiProblemFactory problems,
            ObjectMapper objectMapper,
            java.util.List<HandlerMapping> handlerMappings) {
        this.store = store;
        this.support = support;
        this.actorProvider = actorProvider;
        this.properties = properties;
        this.problems = problems;
        this.objectMapper = objectMapper;
        this.handlerMappings = handlerMappings;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!IDEMPOTENT_METHODS.contains(request.getMethod().toUpperCase()) || isUnsupportedContentType(request)) {
            chain.doFilter(request, response);
            return;
        }

        Optional<IdempotencyKey> key;
        try {
            key = support.from(request);
        } catch (IllegalArgumentException ex) {
            writeProblem(
                    response,
                    request,
                    HttpStatus.BAD_REQUEST,
                    "invalid-idempotency-key",
                    "Invalid Idempotency-Key",
                    ex.getMessage(),
                    "INVALID_IDEMPOTENCY_KEY");
            return;
        }
        if (key.isEmpty()) {
            chain.doFilter(request, response);
            return;
        }

        String operation = resolveOperation(request);
        if (operation == null) {
            chain.doFilter(request, response);
            return;
        }

        CurrentActor actor = actorProvider.current();
        if (actor == null
                || !actor.authenticated()
                || actor.id() == null
                || actor.id().isBlank()) {
            writeProblem(
                    response,
                    request,
                    HttpStatus.UNAUTHORIZED,
                    "unauthenticated-idempotent-operation",
                    "Unauthorized",
                    "Idempotent operations require an authenticated caller.",
                    "UNAUTHENTICATED_IDEMPOTENT_OPERATION");
            return;
        }

        if (request.getContentLengthLong() > properties.maxBodyBytes()) {
            writeProblem(
                    response,
                    request,
                    HttpStatus.PAYLOAD_TOO_LARGE,
                    "idempotency-body-too-large",
                    "Payload Too Large",
                    "Idempotency body exceeds the configured maximum of " + properties.maxBodyBytes() + " bytes.",
                    "IDEMPOTENCY_BODY_TOO_LARGE");
            return;
        }

        BoundedReplayableRequest replayable;
        try {
            replayable = new BoundedReplayableRequest(request, properties.maxBodyBytes());
        } catch (PayloadTooLargeException ex) {
            writeProblem(
                    response,
                    request,
                    HttpStatus.PAYLOAD_TOO_LARGE,
                    "idempotency-body-too-large",
                    "Payload Too Large",
                    "Idempotency body exceeds the configured maximum of " + properties.maxBodyBytes() + " bytes.",
                    "IDEMPOTENCY_BODY_TOO_LARGE");
            return;
        }

        String callerScope = "actor:" + actor.id();
        IdempotencyScope scope = new IdempotencyScope(operation, callerScope, key.get());
        String fingerprint = fingerprint(operation, replayable);
        IdempotencyStore.Claim claim = store.claim(scope, fingerprint, properties.ttl());
        switch (claim.status()) {
            case REPLAY -> replay(response, claim);
            case IN_PROGRESS ->
                writeProblem(
                        response,
                        request,
                        HttpStatus.CONFLICT,
                        "idempotency-in-progress",
                        "Request In Progress",
                        "A request with this idempotency key is still in progress.",
                        "IDEMPOTENCY_IN_PROGRESS");
            case CONFLICT ->
                writeProblem(
                        response,
                        request,
                        HttpStatus.CONFLICT,
                        "idempotency-conflict",
                        "Idempotency Conflict",
                        "This idempotency key was already used with a different request.",
                        "IDEMPOTENCY_CONFLICT");
            case ACQUIRED -> completeAfterChain(scope, fingerprint, replayable, response, chain);
        }
    }

    private void completeAfterChain(
            IdempotencyScope scope,
            String fingerprint,
            BoundedReplayableRequest request,
            HttpServletResponse response,
            FilterChain chain)
            throws IOException, ServletException {
        BoundedResponseWrapper responseWrapper = new BoundedResponseWrapper(response, properties.maxResponseBytes());
        try {
            chain.doFilter(request, responseWrapper);
            if (!responseWrapper.isOverLimit()) {
                store.complete(
                        scope,
                        fingerprint,
                        responseWrapper.getStatus(),
                        responseWrapper.getContentType(),
                        responseWrapper.bodyAsString());
            }
        } finally {
            responseWrapper.copyBodyToResponse();
        }
    }

    private void replay(HttpServletResponse response, IdempotencyStore.Claim claim) throws IOException {
        response.setStatus(claim.responseStatus() == null ? HttpStatus.OK.value() : claim.responseStatus());
        if (claim.responseContentType() != null && !claim.responseContentType().isBlank()) {
            response.setContentType(claim.responseContentType());
        } else {
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        }
        if (claim.responseBody() != null) {
            response.getWriter().write(claim.responseBody());
        }
    }

    private String resolveOperation(HttpServletRequest request) {
        for (HandlerMapping mapping : handlerMappings) {
            try {
                HandlerExecutionChain chain = mapping.getHandler(request);
                if (chain == null || !(chain.getHandler() instanceof HandlerMethod handler)) {
                    continue;
                }
                IdempotentOperation annotation = handler.getMethodAnnotation(IdempotentOperation.class);
                if (annotation == null) {
                    annotation = handler.getBeanType().getAnnotation(IdempotentOperation.class);
                }
                return annotation == null || annotation.value().isBlank()
                        ? null
                        : annotation.value().trim();
            } catch (Exception ignored) {
                // Let the DispatcherServlet produce its normal outcome if MVC cannot resolve the endpoint.
                return null;
            }
        }
        return null;
    }

    private boolean isUnsupportedContentType(HttpServletRequest request) {
        String contentType = request.getContentType();
        return contentType != null
                && contentType.toLowerCase(java.util.Locale.ROOT).startsWith("multipart/");
    }

    private String fingerprint(String operation, BoundedReplayableRequest request) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            update(digest, FINGERPRINT_VERSION);
            update(digest, operation);
            update(digest, request.getMethod());
            update(digest, request.getRequestURI());
            update(digest, request.getQueryString());
            update(digest, mediaType(request.getContentType()));
            update(digest, request.getHeader("If-Match"));
            update(digest, request.getHeader("If-None-Match"));
            update(digest, request.body());
            return FINGERPRINT_VERSION + ":" + java.util.HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    private void update(MessageDigest digest, String value) {
        byte[] bytes = value == null ? new byte[0] : value.getBytes(StandardCharsets.UTF_8);
        digest.update(ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
        digest.update(bytes);
    }

    private void update(MessageDigest digest, byte[] bytes) {
        digest.update(ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
        digest.update(bytes);
    }

    private String mediaType(String contentType) {
        if (contentType == null || contentType.isBlank()) {
            return "";
        }
        int parameterIndex = contentType.indexOf(';');
        return (parameterIndex < 0 ? contentType : contentType.substring(0, parameterIndex))
                .trim()
                .toLowerCase(java.util.Locale.ROOT);
    }

    private void writeProblem(
            HttpServletResponse response,
            HttpServletRequest request,
            HttpStatus status,
            String type,
            String title,
            String detail,
            String code)
            throws IOException {
        ProblemDetail problem = problems.create(status, type, title, detail, code, request);
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(), problem);
    }

    private static final class BoundedReplayableRequest extends HttpServletRequestWrapper {
        private final byte[] body;

        private BoundedReplayableRequest(HttpServletRequest request, long maxBytes) throws IOException {
            super(request);
            this.body = readBounded(request.getInputStream(), maxBytes);
        }

        @Override
        public ServletInputStream getInputStream() {
            return new ByteArrayServletInputStream(body);
        }

        @Override
        public java.io.BufferedReader getReader() {
            return new java.io.BufferedReader(new java.io.InputStreamReader(getInputStream(), StandardCharsets.UTF_8));
        }

        byte[] body() {
            return body;
        }

        private static byte[] readBounded(ServletInputStream input, long maxBytes) throws IOException {
            try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = input.read(buffer)) != -1) {
                    if (output.size() + (long) read > maxBytes) {
                        throw new PayloadTooLargeException();
                    }
                    output.write(buffer, 0, read);
                }
                return output.toByteArray();
            }
        }
    }

    private static final class ByteArrayServletInputStream extends ServletInputStream {
        private final ByteArrayInputStream input;

        private ByteArrayServletInputStream(byte[] body) {
            this.input = new ByteArrayInputStream(body);
        }

        @Override
        public boolean isFinished() {
            return input.available() == 0;
        }

        @Override
        public boolean isReady() {
            return true;
        }

        @Override
        public void setReadListener(ReadListener readListener) {
            throw new UnsupportedOperationException("Asynchronous servlet reads are not supported");
        }

        @Override
        public int read() {
            return input.read();
        }

        @Override
        public int read(byte[] bytes, int offset, int length) {
            return input.read(bytes, offset, length);
        }
    }

    private static final class BoundedResponseWrapper extends HttpServletResponseWrapper {
        private final long maxBytes;
        private final FastByteArrayOutputStream content = new FastByteArrayOutputStream();
        private ServletOutputStream outputStream;
        private PrintWriter writer;
        private boolean overLimit = false;

        private BoundedResponseWrapper(HttpServletResponse response, long maxBytes) {
            super(response);
            this.maxBytes = maxBytes;
        }

        @Override
        public ServletOutputStream getOutputStream() throws IOException {
            if (writer != null) {
                throw new IllegalStateException("getWriter() has already been called for this response");
            }
            if (outputStream == null) {
                outputStream = new BoundedServletOutputStream();
            }
            return outputStream;
        }

        @Override
        public PrintWriter getWriter() throws IOException {
            if (writer != null) {
                return writer;
            }
            if (outputStream != null) {
                throw new IllegalStateException("getOutputStream() has already been called for this response");
            }
            if (writer == null) {
                String encoding = getCharacterEncoding();
                java.nio.charset.Charset charset = (encoding != null && !encoding.isBlank())
                        ? java.nio.charset.Charset.forName(encoding)
                        : StandardCharsets.UTF_8;
                writer = new PrintWriter(new OutputStreamWriter(getOutputStream(), charset));
            }
            return writer;
        }

        boolean isOverLimit() {
            if (writer != null) {
                writer.flush();
            }
            return overLimit || content.size() > maxBytes;
        }

        String bodyAsString() {
            if (writer != null) {
                writer.flush();
            }
            String encoding = getCharacterEncoding();
            if (encoding != null && !encoding.isBlank()) {
                try {
                    return new String(content.toByteArray(), encoding);
                } catch (java.io.UnsupportedEncodingException ignored) {
                }
            }
            return new String(content.toByteArray(), StandardCharsets.UTF_8);
        }

        void copyBodyToResponse() throws IOException {
            if (writer != null) {
                writer.flush();
            }
            if (content.size() > 0) {
                ServletOutputStream out = getResponse().getOutputStream();
                content.writeTo(out);
                content.reset();
                out.flush();
            }
        }

        private class BoundedServletOutputStream extends ServletOutputStream {
            @Override
            public boolean isReady() {
                return true;
            }

            @Override
            public void setWriteListener(WriteListener writeListener) {
                throw new UnsupportedOperationException("Asynchronous servlet writes are not supported");
            }

            @Override
            public void write(int b) throws IOException {
                if (overLimit) {
                    getResponse().getOutputStream().write(b);
                    return;
                }
                if (content.size() + 1 > maxBytes) {
                    overLimit = true;
                    content.writeTo(getResponse().getOutputStream());
                    content.reset();
                    getResponse().getOutputStream().write(b);
                    return;
                }
                content.write(b);
            }

            @Override
            public void write(byte[] b, int off, int len) throws IOException {
                if (len <= 0) {
                    return;
                }
                if (overLimit) {
                    getResponse().getOutputStream().write(b, off, len);
                    return;
                }
                long currentSize = content.size();
                if (currentSize + (long) len > maxBytes) {
                    overLimit = true;
                    // Limit replay storage, never truncate the live response.
                    content.writeTo(getResponse().getOutputStream());
                    content.reset();
                    getResponse().getOutputStream().write(b, off, len);
                    return;
                }
                content.write(b, off, len);
            }
        }
    }

    private static final class PayloadTooLargeException extends IOException {}
}
