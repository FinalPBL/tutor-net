package com.tutornet.marketplace.platform.configuration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("subscription-client")
public record SubscriptionClientProperties(String baseUrl) {}
