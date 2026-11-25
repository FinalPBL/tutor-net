package com.tutornet.profile.platform.logging;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.LoggerContext;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.context.annotation.Configuration;

class StructuredLoggingStdoutDefaultTest {
    @Test
    void defaultRuntimeUsesStructuredConsoleWithoutDuplicateFileAppender() {
        String previousLogFile = System.clearProperty("LOG_FILE");
        try {
            LoggingSystem.get(Thread.currentThread().getContextClassLoader()).cleanUp();
            try (var ignored = new SpringApplicationBuilder(TestApplication.class)
                    .web(WebApplicationType.NONE)
                    .properties("spring.main.banner-mode=off")
                    .run()) {
                LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
                var root = context.getLogger(Logger.ROOT_LOGGER_NAME);

                assertThat(root.getAppender("CONSOLE")).isNotNull();
                assertThat(root.getAppender("FILE")).isNull();
            }
        } finally {
            if (previousLogFile != null) {
                System.setProperty("LOG_FILE", previousLogFile);
            }
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class TestApplication {}
}
