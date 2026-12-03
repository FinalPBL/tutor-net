package com.tutornet.subscription.platform.configuration;

import com.tutornet.subscription.domain.QuotaPolicy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SubscriptionConfiguration {
    @Bean
    QuotaPolicy subscriptionQuotaPolicy(SubscriptionQuotaProperties properties) {
        return properties.policy();
    }
}
