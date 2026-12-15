package com.tutornet.aimatching.infrastructure;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;

@ConfigurationProperties("matching")
public record MatchingProperties(
        String marketplaceBaseUrl,
        String searchBaseUrl,
        boolean socialGraphTieBreakEnabled,
        String socialGraphBaseUrl,
        int localE5Port) {
    public MatchingProperties(String marketplaceBaseUrl, String searchBaseUrl) {
        this(marketplaceBaseUrl, searchBaseUrl, false, "");
    }

    public MatchingProperties(
            String marketplaceBaseUrl,
            String searchBaseUrl,
            boolean socialGraphTieBreakEnabled,
            String socialGraphBaseUrl) {
        this(marketplaceBaseUrl, searchBaseUrl, socialGraphTieBreakEnabled, socialGraphBaseUrl, 0);
    }

    @ConstructorBinding
    public MatchingProperties {
        marketplaceBaseUrl = normalize(marketplaceBaseUrl);
        searchBaseUrl = normalize(searchBaseUrl);
        socialGraphBaseUrl = normalize(socialGraphBaseUrl);
        if (localE5Port < 0 || localE5Port > 65535) {
            throw new IllegalArgumentException("matching.local-e5-port must be between 0 and 65535");
        }
    }

    private static String normalize(String value) {
        if (value == null || value.isBlank()) return "";
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}
