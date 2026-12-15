package com.tutornet.aimatching.infrastructure;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;

@ConfigurationProperties("matching.assistant")
public record AssistantProperties(
        String jwtAudience, boolean questionParserEnabled, boolean externalParserEgressApproved, int localQwenPort) {
    public AssistantProperties() {
        this("", false, false);
    }

    public AssistantProperties(String jwtAudience) {
        this(jwtAudience, false, false);
    }

    public AssistantProperties(
            String jwtAudience, boolean questionParserEnabled, boolean externalParserEgressApproved) {
        this(jwtAudience, questionParserEnabled, externalParserEgressApproved, 0);
    }

    @ConstructorBinding
    public AssistantProperties {
        jwtAudience = jwtAudience == null ? "" : jwtAudience.trim();
        if (localQwenPort < 0 || localQwenPort > 65535) {
            throw new IllegalArgumentException("local Qwen port is invalid");
        }
    }
}
