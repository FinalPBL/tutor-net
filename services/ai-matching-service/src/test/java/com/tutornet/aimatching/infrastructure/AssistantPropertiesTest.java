package com.tutornet.aimatching.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class AssistantPropertiesTest {
    private final ApplicationContextRunner context =
            new ApplicationContextRunner().withUserConfiguration(PropertiesConfiguration.class);

    @Test
    void defaultsKeepAudienceEmptyAndParserAndExternalEgressDisabled() {
        context.run(application -> {
            assertThat(application).hasNotFailed();
            AssistantProperties properties = application.getBean(AssistantProperties.class);
            assertThat(properties.jwtAudience()).isEmpty();
            assertThat(properties.questionParserEnabled()).isFalse();
            assertThat(properties.externalParserEgressApproved()).isFalse();
        });
    }

    @Test
    void explicitAssistantConfigurationBindsAllFields() {
        context.withPropertyValues(
                        "matching.assistant.jwt-audience= tutornet-api ",
                        "matching.assistant.question-parser-enabled=true",
                        "matching.assistant.external-parser-egress-approved=true")
                .run(application -> {
                    assertThat(application).hasNotFailed();
                    AssistantProperties properties = application.getBean(AssistantProperties.class);
                    assertThat(properties.jwtAudience()).isEqualTo("tutornet-api");
                    assertThat(properties.questionParserEnabled()).isTrue();
                    assertThat(properties.externalParserEgressApproved()).isTrue();
                });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(AssistantProperties.class)
    static class PropertiesConfiguration {}
}
