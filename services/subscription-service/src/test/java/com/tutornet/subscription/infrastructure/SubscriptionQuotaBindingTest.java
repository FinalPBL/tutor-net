package com.tutornet.subscription.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.tutornet.subscription.domain.Plan;
import com.tutornet.subscription.domain.QuotaPolicy;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class SubscriptionQuotaBindingTest {

    @Test
    void bindsFreeQuotaAndExposesOnePolicy() {
        new ApplicationContextRunner()
                .withUserConfiguration(BindingConfiguration.class, SubscriptionConfiguration.class)
                .withPropertyValues("subscription.quota.FREE=17")
                .run(context -> {
                    assertThat(context).hasSingleBean(QuotaPolicy.class);
                    assertThat(context.getBean(SubscriptionQuotaProperties.class)
                                    .getQuota())
                            .containsEntry(Plan.FREE, 17);
                    assertThat(context.getBean(QuotaPolicy.class).limit(Plan.FREE))
                            .isEqualTo(17);
                });
    }

    @Configuration(proxyBeanMethods = false)
    @ConfigurationPropertiesScan(basePackageClasses = SubscriptionQuotaProperties.class)
    static class BindingConfiguration {}
}
