package com.tutornet.socialcontent.platform.async;

import com.tutornet.socialcontent.platform.context.RequestContextHolder;
import java.util.Map;
import java.util.concurrent.Executor;
import org.slf4j.MDC;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.TaskDecorator;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

@Configuration(proxyBeanMethods = false)
@EnableAsync
public class AsyncConfiguration {
    @Bean
    TaskDecorator contextTaskDecorator() {
        return task -> {
            Map<String, String> mdc = MDC.getCopyOfContextMap();
            var context = RequestContextHolder.current().orElse(null);
            SecurityContext securityContext = SecurityContextHolder.getContext();
            return () -> {
                try {
                    if (mdc != null) {
                        MDC.setContextMap(mdc);
                    } else {
                        MDC.clear();
                    }
                    if (context != null) {
                        RequestContextHolder.set(context);
                    }
                    SecurityContextHolder.setContext(securityContext);
                    task.run();
                } finally {
                    MDC.clear();
                    RequestContextHolder.clear();
                    SecurityContextHolder.clearContext();
                }
            };
        };
    }

    @Bean(name = "applicationTaskExecutor")
    Executor applicationTaskExecutor(TaskDecorator contextTaskDecorator) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(16);
        executor.setQueueCapacity(500);
        executor.setThreadNamePrefix("app-async-");
        executor.setTaskDecorator(contextTaskDecorator);
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(20);
        executor.initialize();
        return executor;
    }
}
