package com.tutornet.aimatching.adapter.out.http;

import com.tutornet.aimatching.application.MatchingDependencyUnavailableException;
import java.net.URI;

final class MatchingDependencyOrigin {
    private MatchingDependencyOrigin() {}

    static URI parse(String configuredUrl, String dependency) {
        if (configuredUrl == null || configuredUrl.isBlank()) {
            throw new MatchingDependencyUnavailableException(dependency);
        }
        URI origin;
        try {
            origin = URI.create(configuredUrl);
        } catch (IllegalArgumentException invalidUri) {
            throw new MatchingDependencyUnavailableException(dependency);
        }
        if (!("http".equals(origin.getScheme()) || "https".equals(origin.getScheme()))
                || origin.getHost() == null
                || origin.getRawUserInfo() != null
                || origin.getRawQuery() != null
                || origin.getRawFragment() != null
                || !origin.getRawPath().isEmpty()) {
            throw new MatchingDependencyUnavailableException(dependency);
        }
        return origin;
    }
}
