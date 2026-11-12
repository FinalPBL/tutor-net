package com.tutornet.marketplace.platform.configuration;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("tutornet.grpc.skill")
public record SkillGrpcClientProperties(
        boolean enabled,
        String target,
        String authority,
        String certificateChain,
        String privateKey,
        String trustCertificateCollection,
        String clientIdentity,
        Duration deadline,
        int maxRetries) {}
