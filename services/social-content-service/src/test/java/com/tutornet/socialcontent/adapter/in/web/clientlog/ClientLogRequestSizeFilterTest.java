package com.tutornet.socialcontent.adapter.in.web.clientlog;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.socialcontent.platform.configuration.ObservabilityProperties;
import com.tutornet.socialcontent.platform.web.error.ApiProblemFactory;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class ClientLogRequestSizeFilterTest {
    private final ClientLogRequestSizeFilter filter = new ClientLogRequestSizeFilter(
            new ObservabilityProperties(
                    Duration.ofSeconds(1),
                    Duration.ofMillis(500),
                    new ObservabilityProperties.ClientLogging(true, 100, 8, 1024)),
            new ApiProblemFactory(),
            new ObjectMapper().findAndRegisterModules());

    @Test
    void rejectsDeclaredOversizeWithProblemDetailBeforeChain() throws Exception {
        MockHttpServletRequest request = request("0123456789");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean chainCalled = new AtomicBoolean();

        filter.doFilter(request, response, (req, res) -> chainCalled.set(true));

        assertThat(chainCalled).isFalse();
        assertThat(response.getStatus()).isEqualTo(413);
        assertThat(response.getContentType()).startsWith("application/problem+json");
        assertThat(response.getContentAsString()).contains("PAYLOAD_TOO_LARGE");
    }

    @Test
    void rejectsActualOversizeWhenLengthIsUnknown() throws Exception {
        MockHttpServletRequest request =
                new MockHttpServletRequest("POST", ClientLogRequestSizeFilter.CLIENT_LOG_BATCH_PATH) {
                    @Override
                    public long getContentLengthLong() {
                        return -1;
                    }
                };
        request.setContent("0123456789".getBytes(StandardCharsets.UTF_8));
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean chainCalled = new AtomicBoolean();

        filter.doFilter(request, response, (req, res) -> chainCalled.set(true));

        assertThat(chainCalled).isFalse();
        assertThat(response.getStatus()).isEqualTo(413);
        assertThat(response.getContentAsString()).contains("PAYLOAD_TOO_LARGE");
    }

    @Test
    void replaysBoundedBodyToDownstreamChain() throws Exception {
        MockHttpServletRequest request = request("12345678");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean chainCalled = new AtomicBoolean();

        filter.doFilter(request, response, (req, res) -> {
            chainCalled.set(true);
            assertThat(req.getInputStream().readAllBytes()).isEqualTo("12345678".getBytes(StandardCharsets.UTF_8));
        });

        assertThat(chainCalled).isTrue();
        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    void bypassesNonTargetEndpoint() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/other");
        request.setContent("0123456789".getBytes(StandardCharsets.UTF_8));
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean chainCalled = new AtomicBoolean();

        filter.doFilter(request, response, (req, res) -> chainCalled.set(true));

        assertThat(chainCalled).isTrue();
        assertThat(response.getStatus()).isEqualTo(200);
    }

    private MockHttpServletRequest request(String body) throws IOException {
        MockHttpServletRequest request =
                new MockHttpServletRequest("POST", ClientLogRequestSizeFilter.CLIENT_LOG_BATCH_PATH);
        request.setContentType("application/json");
        request.setContent(body.getBytes(StandardCharsets.UTF_8));
        return request;
    }
}
