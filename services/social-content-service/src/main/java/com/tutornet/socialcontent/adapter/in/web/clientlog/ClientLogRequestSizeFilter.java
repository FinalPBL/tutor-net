package com.tutornet.socialcontent.adapter.in.web.clientlog;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.socialcontent.platform.configuration.ObservabilityProperties;
import com.tutornet.socialcontent.platform.web.error.ApiProblemFactory;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Endpoint-local byte limit for client-log ingestion.
 *
 * <p>This filter buffers only the configured bounded payload and supplies a replayable request to MVC.
 * It deliberately applies to one endpoint rather than imposing a global limit on unrelated APIs.
 */
@Component
@ConditionalOnProperty(prefix = "platform.observability.client-logging", name = "enabled", havingValue = "true")
@Order(Ordered.HIGHEST_PRECEDENCE + 15)
public class ClientLogRequestSizeFilter extends OncePerRequestFilter {
    static final String CLIENT_LOG_BATCH_PATH = "/api/v1/client-logs/batch";

    private final ObservabilityProperties properties;
    private final ApiProblemFactory problems;
    private final ObjectMapper objectMapper;

    public ClientLogRequestSizeFilter(
            ObservabilityProperties properties, ApiProblemFactory problems, ObjectMapper objectMapper) {
        this.properties = properties;
        this.problems = problems;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !"POST".equalsIgnoreCase(request.getMethod()) || !CLIENT_LOG_BATCH_PATH.equals(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        long maxBodyBytes = properties.clientLogging().maxBodyBytes();
        if (request.getContentLengthLong() > maxBodyBytes) {
            writePayloadTooLarge(response, request, maxBodyBytes);
            return;
        }

        try {
            chain.doFilter(new BoundedReplayableRequest(request, maxBodyBytes), response);
        } catch (PayloadTooLargeException ex) {
            writePayloadTooLarge(response, request, maxBodyBytes);
        }
    }

    private void writePayloadTooLarge(HttpServletResponse response, HttpServletRequest request, long maxBodyBytes)
            throws IOException {
        if (response.isCommitted()) {
            return;
        }
        ProblemDetail problem = problems.create(
                HttpStatus.PAYLOAD_TOO_LARGE,
                "payload-too-large",
                "Payload Too Large",
                "Request body exceeds the maximum allowed size of " + maxBodyBytes + " bytes.",
                "PAYLOAD_TOO_LARGE",
                request);
        response.resetBuffer();
        response.setStatus(HttpStatus.PAYLOAD_TOO_LARGE.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(), problem);
    }

    private static final class BoundedReplayableRequest extends HttpServletRequestWrapper {
        private final byte[] body;

        private BoundedReplayableRequest(HttpServletRequest request, long maxBodyBytes) throws IOException {
            super(request);
            this.body = readBounded(request.getInputStream(), maxBodyBytes);
        }

        @Override
        public ServletInputStream getInputStream() {
            return new ByteArrayServletInputStream(body);
        }

        @Override
        public java.io.BufferedReader getReader() {
            return new java.io.BufferedReader(new java.io.InputStreamReader(getInputStream(), StandardCharsets.UTF_8));
        }

        @Override
        public int getContentLength() {
            return body.length;
        }

        @Override
        public long getContentLengthLong() {
            return body.length;
        }

        private static byte[] readBounded(ServletInputStream input, long maxBodyBytes) throws IOException {
            try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = input.read(buffer)) != -1) {
                    if (output.size() + (long) read > maxBodyBytes) {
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
        public int read(byte[] buffer, int offset, int length) {
            return input.read(buffer, offset, length);
        }
    }

    private static final class PayloadTooLargeException extends IOException {}
}
