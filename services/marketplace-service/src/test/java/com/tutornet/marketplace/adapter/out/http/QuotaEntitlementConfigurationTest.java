package com.tutornet.marketplace.adapter.out.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tutornet.marketplace.application.port.out.QuotaEntitlementPort;
import com.tutornet.marketplace.domain.DomainException;
import com.tutornet.marketplace.platform.configuration.SubscriptionClientProperties;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.web.client.RestClient;

class QuotaEntitlementConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(QuotaConfiguration.class)
            .withPropertyValues("subscription-client.base-url=http://subscription.test");

    @Test
    void disabledSubscriptionProvidesFailClosedPortWithoutRemoteClient() {
        contextRunner.withPropertyValues("subscription-client.enabled=false").run(context -> {
            assertThat(context).hasSingleBean(QuotaEntitlementPort.class);
            assertThat(context).hasSingleBean(UnavailableQuotaEntitlementPort.class);
            assertThat(context).doesNotHaveBean(SubscriptionQuotaClient.class);

            assertThatThrownBy(() -> context.getBean(QuotaEntitlementPort.class)
                            .consume(UUID.randomUUID(), UUID.randomUUID(), "MARKETPLACE_REQUEST", UUID.randomUUID()))
                    .isInstanceOf(DomainException.class)
                    .satisfies(error -> {
                        DomainException exception = (DomainException) error;
                        assertThat(exception.code()).isEqualTo("DEPENDENCY_UNAVAILABLE");
                        assertThat(exception.getMessage()).contains("SUBSCRIPTION_ENABLED=false");
                    });
        });
    }

    @Test
    void enabledSubscriptionProvidesRemoteClientWithoutDisabledPort() {
        contextRunner.withPropertyValues("subscription-client.enabled=true").run(context -> {
            assertThat(context).hasSingleBean(QuotaEntitlementPort.class);
            assertThat(context).hasSingleBean(SubscriptionQuotaClient.class);
            assertThat(context).doesNotHaveBean(UnavailableQuotaEntitlementPort.class);
        });
    }

    @Configuration(proxyBeanMethods = false)
    @Import({SubscriptionQuotaClient.class, UnavailableQuotaEntitlementPort.class})
    static class QuotaConfiguration {
        @Bean
        RestClient.Builder restClientBuilder() {
            return RestClient.builder();
        }

        @Bean
        SubscriptionClientProperties subscriptionClientProperties() {
            return new SubscriptionClientProperties("http://subscription.test");
        }
    }
}
