package com.tutornet.aimatching.infrastructure;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("matching")
public record MatchingProperties(String marketplaceBaseUrl, String searchBaseUrl) {
    public MatchingProperties {
        marketplaceBaseUrl = normalize(marketplaceBaseUrl);
        searchBaseUrl = normalize(searchBaseUrl);
    }

    private static String normalize(String value) {
        if (value == null || value.isBlank()) return "";
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}
