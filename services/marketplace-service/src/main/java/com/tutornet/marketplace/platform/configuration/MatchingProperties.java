package com.tutornet.marketplace.platform.configuration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("matching")
public record MatchingProperties(String searchBaseUrl) {
    public MatchingProperties {
        searchBaseUrl = searchBaseUrl == null || searchBaseUrl.isBlank()
                ? ""
                : searchBaseUrl.replaceFirst("/$", "");
    }
}
