package com.tutornet.identity.platform.grpc;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "tutornet.grpc.server")
public record GrpcServerProperties(
        boolean enabled,
        int port,
        String certificateChain,
        String privateKey,
        String trustCertificateCollection,
        String allowedClientIdentity,
        Duration shutdownTimeout) {}
