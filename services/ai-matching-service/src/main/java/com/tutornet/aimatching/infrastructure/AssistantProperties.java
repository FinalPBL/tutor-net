package com.tutornet.aimatching.infrastructure;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;

@ConfigurationProperties("matching.assistant")
public record AssistantProperties(
        String jwtAudience, boolean questionParserEnabled, boolean externalParserEgressApproved) {
    public AssistantProperties() {
        this("", false, false);
    }

    public AssistantProperties(String jwtAudience) {
        this(jwtAudience, false, false);
    }

    @ConstructorBinding
    public AssistantProperties {
        jwtAudience = jwtAudience == null ? "" : jwtAudience.trim();
    }
}
