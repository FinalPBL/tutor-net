package com.tutornet.socialcontent.platform.async;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutornet.socialcontent.platform.context.RequestContext;
import com.tutornet.socialcontent.platform.context.RequestContextHolder;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.TaskDecorator;
import org.springframework.scheduling.annotation.Async;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

@SpringJUnitConfig(classes = {AsyncConfiguration.class, AsyncContextPropagationTest.TestConfig.class})
class AsyncContextPropagationTest {

    @Autowired
    private AsyncTestService asyncTestService;

    @Autowired
    private TaskDecorator contextTaskDecorator;

    @AfterEach
    void tearDown() {
        MDC.clear();
        RequestContextHolder.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void testContextPropagationInAsyncMethod() throws Exception {
        MDC.put("correlationId", "corr-async-123");
        RequestContext requestContext =
                new RequestContext("req-async-123", "corr-async-123", "trace-1", "span-1", "user-1", "en");
        RequestContextHolder.set(requestContext);

        SecurityContext securityContext =
                new SecurityContextImpl(new UsernamePasswordAuthenticationToken("testuser", "pass"));
        SecurityContextHolder.setContext(securityContext);

        CompletableFuture<AsyncCapturedContext> future = asyncTestService.executeAsync();
        AsyncCapturedContext captured = future.get(5, TimeUnit.SECONDS);

        assertThat(captured.mdcCorrelationId()).isEqualTo("corr-async-123");
        assertThat(captured.requestContext()).isPresent();
        assertThat(captured.requestContext().get().requestId()).isEqualTo("req-async-123");
        assertThat(captured.requestContext().get().correlationId()).isEqualTo("corr-async-123");
        assertThat(captured.securityContext()).isNotNull();
        assertThat(captured.securityContext().getAuthentication().getName()).isEqualTo("testuser");
    }

    @Test
    void testCleanupInWorkerThreadAfterTaskExecution() throws Exception {
        MDC.put("correlationId", "corr-cleanup");
        RequestContext requestContext =
                new RequestContext("req-cleanup", "corr-cleanup", "trace-c", "span-c", "user-c", "en");
        RequestContextHolder.set(requestContext);

        SecurityContext securityContext =
                new SecurityContextImpl(new UsernamePasswordAuthenticationToken("user-cleanup", "pass"));
        SecurityContextHolder.setContext(securityContext);

        CompletableFuture<Void> workerCheck = new CompletableFuture<>();

        Runnable task = () -> {
            assertThat(MDC.get("correlationId")).isEqualTo("corr-cleanup");
            assertThat(RequestContextHolder.current()).isPresent();
            assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
        };

        Runnable decorated = contextTaskDecorator.decorate(task);

        MDC.clear();
        RequestContextHolder.clear();
        SecurityContextHolder.clearContext();

        Thread thread = new Thread(() -> {
            decorated.run();
            boolean mdcCleared = MDC.get("correlationId") == null;
            boolean requestContextCleared = RequestContextHolder.current().isEmpty();
            boolean securityContextCleared = SecurityContextHolder.getContext().getAuthentication() == null;
            if (mdcCleared && requestContextCleared && securityContextCleared) {
                workerCheck.complete(null);
            } else {
                workerCheck.completeExceptionally(new AssertionError("Context was not properly cleaned up"));
            }
        });

        thread.start();
        thread.join();

        assertThat(workerCheck.get(5, TimeUnit.SECONDS)).isNull();
    }

    record AsyncCapturedContext(
            String mdcCorrelationId,
            java.util.Optional<RequestContext> requestContext,
            SecurityContext securityContext) {}

    @Configuration
    static class TestConfig {
        @Bean
        public AsyncTestService asyncTestService() {
            return new AsyncTestService();
        }
    }

    static class AsyncTestService {
        @Async("applicationTaskExecutor")
        public CompletableFuture<AsyncCapturedContext> executeAsync() {
            AsyncCapturedContext captured = new AsyncCapturedContext(
                    MDC.get("correlationId"), RequestContextHolder.current(), SecurityContextHolder.getContext());
            return CompletableFuture.completedFuture(captured);
        }
    }
}
