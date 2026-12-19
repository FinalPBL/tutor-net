package com.tutornet.subscription.platform.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.subscription.platform.configuration.HttpClientProperties;
import com.tutornet.subscription.platform.httpclient.RestClientConfiguration;
import com.tutornet.subscription.platform.web.error.ApiProblemFactory;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.util.ClassUtils;
import org.springframework.web.client.RestClient;

class SecurityErrorWriterContextTest {
    private static final String JACKSON2_AUTO_CONFIGURATION =
            "org.springframework.boot.jackson2.autoconfigure.Jackson2AutoConfiguration";
    private static final String REST_CLIENT_AUTO_CONFIGURATION =
            "org.springframework.boot.restclient.autoconfigure.RestClientAutoConfiguration";

    @Test
    void createsSecurityAndPlatformRestClientBeansWithBootAutoConfiguration() {
        ClassLoader classLoader = getClass().getClassLoader();
        assertThat(ClassUtils.isPresent(JACKSON2_AUTO_CONFIGURATION, classLoader))
                .as("Spring Boot Jackson 2 auto-configuration must be on the service runtime classpath")
                .isTrue();
        assertThat(ClassUtils.isPresent(REST_CLIENT_AUTO_CONFIGURATION, classLoader))
                .as("Spring Boot RestClient auto-configuration must be on the service runtime classpath")
                .isTrue();

        Class<?> jackson2AutoConfiguration = ClassUtils.resolveClassName(JACKSON2_AUTO_CONFIGURATION, classLoader);
        Class<?> restClientAutoConfiguration = ClassUtils.resolveClassName(REST_CLIENT_AUTO_CONFIGURATION, classLoader);

        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(jackson2AutoConfiguration, restClientAutoConfiguration))
                .withUserConfiguration(SecurityErrorWriterConfiguration.class)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(ObjectMapper.class);
                    assertThat(context).hasSingleBean(RestSecurityErrorWriter.class);
                    assertThat(context).hasSingleBean(RestClient.Builder.class);
                    assertThat(context).hasBean("platformRestClient");
                });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(HttpClientProperties.class)
    @Import({
        ApiProblemFactory.class,
        RestSecurityErrorWriter.class,
        RestClientConfiguration.class
    })
    static class SecurityErrorWriterConfiguration {}
}
