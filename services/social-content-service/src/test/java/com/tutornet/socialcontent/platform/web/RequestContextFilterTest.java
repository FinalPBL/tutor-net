package com.tutornet.socialcontent.platform.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutornet.socialcontent.platform.context.RequestContextHolder;
import com.tutornet.socialcontent.platform.id.RandomUuidGenerator;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RequestContextFilterTest {
    @Test
    void filterPopulatesAndCleansContextAndMdc() throws ServletException, IOException {
        RequestContextFilter filter = new RequestContextFilter(
                new RandomUuidGenerator(),
                new StaticListableBeanFactory().getBeanProvider(io.micrometer.tracing.Tracer.class));
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Request-Id", "req-12345");
        request.addHeader("X-Correlation-Id", "corr-67890");
        MockHttpServletResponse response = new MockHttpServletResponse();

        FilterChain chain = (req, res) -> {
            var ctx = RequestContextHolder.current();
            assertThat(ctx).isPresent();
            assertThat(ctx.get().requestId()).isEqualTo("req-12345");
            assertThat(ctx.get().correlationId()).isEqualTo("corr-67890");
            assertThat(MDC.get("requestId")).isEqualTo("req-12345");
        };

        filter.doFilter(request, response, chain);

        assertThat(RequestContextHolder.current()).isEmpty();
        assertThat(MDC.get("requestId")).isNull();
        assertThat(response.getHeader("X-Request-Id")).isEqualTo("req-12345");
        assertThat(response.getHeader("X-Correlation-Id")).isEqualTo("corr-67890");
    }
}
