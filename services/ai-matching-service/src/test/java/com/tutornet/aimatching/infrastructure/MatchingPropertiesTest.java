package com.tutornet.aimatching.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class MatchingPropertiesTest {
    private final ApplicationContextRunner context =
            new ApplicationContextRunner().withUserConfiguration(PropertiesConfiguration.class);

    @Test
    void defaultConfigurationCannotEnableGraphLookup() {
        context.withPropertyValues(
                        "matching.marketplace-base-url=http://marketplace.test",
                        "matching.search-base-url=http://search.test")
                .run(application -> {
                    assertThat(application).hasNotFailed();
                    MatchingProperties properties = application.getBean(MatchingProperties.class);
                    assertThat(properties.socialGraphTieBreakEnabled()).isFalse();
                    assertThat(properties.socialGraphBaseUrl()).isEmpty();
                });
    }

    @Test
    void explicitGraphConfigurationBindsAllFields() {
        context.withPropertyValues(
                        "matching.marketplace-base-url=http://marketplace.test",
                        "matching.search-base-url=http://search.test",
                        "matching.social-graph-tie-break-enabled=true",
                        "matching.social-graph-base-url=http://graph.test/")
                .run(application -> {
                    assertThat(application).hasNotFailed();
                    MatchingProperties properties = application.getBean(MatchingProperties.class);
                    assertThat(properties.socialGraphTieBreakEnabled()).isTrue();
                    assertThat(properties.socialGraphBaseUrl()).isEqualTo("http://graph.test");
                    assertThat(properties.marketplaceBaseUrl()).isEqualTo("http://marketplace.test");
                    assertThat(properties.searchBaseUrl()).isEqualTo("http://search.test");
                });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(MatchingProperties.class)
    static class PropertiesConfiguration {}
}
