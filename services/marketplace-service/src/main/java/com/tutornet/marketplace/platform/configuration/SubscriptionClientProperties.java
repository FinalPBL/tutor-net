package com.tutornet.marketplace.platform.configuration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("subscription-client")
/** Approved service JWT used for the authenticated Subscription client; blank disables the client path. */
public record SubscriptionClientProperties(String baseUrl, String serviceToken) {}
