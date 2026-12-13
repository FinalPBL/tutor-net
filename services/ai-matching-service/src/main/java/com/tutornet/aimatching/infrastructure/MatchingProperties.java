package com.tutornet.aimatching.infrastructure;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;

@ConfigurationProperties("matching")
public record MatchingProperties(
        String marketplaceBaseUrl,
        String searchBaseUrl,
        boolean socialGraphTieBreakEnabled,
        String socialGraphBaseUrl) {
    public MatchingProperties(String marketplaceBaseUrl, String searchBaseUrl) {
        this(marketplaceBaseUrl, searchBaseUrl, false, "");
    }

    @ConstructorBinding
    public MatchingProperties {
        marketplaceBaseUrl = normalize(marketplaceBaseUrl);
        searchBaseUrl = normalize(searchBaseUrl);
        socialGraphBaseUrl = normalize(socialGraphBaseUrl);
    }

    private static String normalize(String value) {
        if (value == null || value.isBlank()) return "";
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}
