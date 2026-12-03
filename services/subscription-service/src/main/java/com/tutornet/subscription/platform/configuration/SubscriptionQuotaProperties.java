package com.tutornet.subscription.platform.configuration;

import com.tutornet.subscription.domain.Plan;
import com.tutornet.subscription.domain.QuotaPolicy;
import java.util.EnumMap;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("subscription")
public class SubscriptionQuotaProperties {
    private final Map<Plan, Integer> quota = new EnumMap<>(Plan.class);

    public Map<Plan, Integer> getQuota() {
        return quota;
    }

    public QuotaPolicy policy() {
        return new QuotaPolicy(quota);
    }
}
