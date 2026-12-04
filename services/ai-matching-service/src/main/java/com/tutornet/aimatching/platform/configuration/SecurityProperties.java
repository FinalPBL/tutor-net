package com.tutornet.aimatching.platform.configuration;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("platform.security")
public record SecurityProperties(
        Mode mode,
        boolean corsEnabled,
        List<String> corsAllowedOrigins,
        String jwtIssuerUri,
        String jwtJwkSetUri,
        String jwtAudience,
        boolean permitPrometheusUnauthenticated) {
    public SecurityProperties(
            Mode mode,
            boolean corsEnabled,
            List<String> corsAllowedOrigins,
            String jwtIssuerUri,
            boolean permitPrometheusUnauthenticated) {
        this(mode, corsEnabled, corsAllowedOrigins, jwtIssuerUri, "", "tutornet-api", permitPrometheusUnauthenticated);
    }

    public SecurityProperties {
        if (mode == null) mode = Mode.DENY_ALL;
        if (corsAllowedOrigins == null) corsAllowedOrigins = List.of();
        if (jwtJwkSetUri == null) jwtJwkSetUri = "";
        if (jwtAudience == null) jwtAudience = "";
    }

    public enum Mode {
        DENY_ALL,
        PERMIT_ALL,
        JWT
    }
}
