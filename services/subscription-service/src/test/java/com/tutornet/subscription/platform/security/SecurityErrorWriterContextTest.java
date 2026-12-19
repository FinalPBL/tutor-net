package com.tutornet.subscription.platform.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.subscription.platform.web.error.ApiProblemFactory;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.util.ClassUtils;

class SecurityErrorWriterContextTest {
    private static final String JACKSON2_AUTO_CONFIGURATION =
            "org.springframework.boot.jackson2.autoconfigure.Jackson2AutoConfiguration";

    @Test
    void createsSecurityErrorWriterWithJackson2ObjectMapper() {
        assertThat(ClassUtils.isPresent(JACKSON2_AUTO_CONFIGURATION, getClass().getClassLoader()))
                .as("Spring Boot Jackson 2 auto-configuration must be on the service runtime classpath")
                .isTrue();

        Class<?> jackson2AutoConfiguration =
                ClassUtils.resolveClassName(JACKSON2_AUTO_CONFIGURATION, getClass().getClassLoader());

        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(jackson2AutoConfiguration))
                .withUserConfiguration(SecurityErrorWriterConfiguration.class)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(ObjectMapper.class);
                    assertThat(context).hasSingleBean(RestSecurityErrorWriter.class);
                });
    }

    @Configuration(proxyBeanMethods = false)
    @Import({ApiProblemFactory.class, RestSecurityErrorWriter.class})
    static class SecurityErrorWriterConfiguration {}
}
