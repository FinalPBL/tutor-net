package com.tutornet.socialcontent.platform.configuration;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;

@ConfigurationProperties("platform.security")
public record SecurityProperties(
        Mode mode,
        boolean corsEnabled,
        List<String> corsAllowedOrigins,
        String jwtIssuerUri,
        boolean permitPrometheusUnauthenticated,
        String jwtJwkSetUri,
        String jwtAudience) {
    @ConstructorBinding
    public SecurityProperties {
        if (mode == null) mode = Mode.DENY_ALL;
        if (corsAllowedOrigins == null) corsAllowedOrigins = List.of();
    }

    public SecurityProperties(
            Mode mode,
            boolean corsEnabled,
            List<String> corsAllowedOrigins,
            String jwtIssuerUri,
            boolean permitPrometheusUnauthenticated) {
        this(mode, corsEnabled, corsAllowedOrigins, jwtIssuerUri, permitPrometheusUnauthenticated, null, null);
    }

    public enum Mode {
        DENY_ALL,
        PERMIT_ALL,
        JWT
    }
}
