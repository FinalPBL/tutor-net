package com.tutornet.profile.adapter.out.grpc;

import com.tutornet.contracts.identity.v1.IdentityAccessServiceGrpc;
import io.grpc.ManagedChannel;
import io.grpc.netty.shaded.io.grpc.netty.GrpcSslContexts;
import io.grpc.netty.shaded.io.grpc.netty.NettyChannelBuilder;
import java.nio.file.Files;
import java.nio.file.Path;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "identity.transport", havingValue = "grpc")
@EnableConfigurationProperties(GrpcIdentityProperties.class)
public class GrpcIdentityClientConfiguration {
    @Bean(destroyMethod = "shutdownNow")
    ManagedChannel identityGrpcChannel(GrpcIdentityProperties properties) {
        requireFile(properties.trustCertificateCollection(), "identity.grpc.trust-certificate-collection");
        requireFile(properties.clientCertificateChain(), "identity.grpc.client-certificate-chain");
        requireFile(properties.clientPrivateKey(), "identity.grpc.client-private-key");
        if (properties.target() == null || properties.target().isBlank())
            throw new IllegalArgumentException("identity.grpc.target is required");
        try {
            var ssl = GrpcSslContexts.forClient()
                    .trustManager(
                            Path.of(properties.trustCertificateCollection()).toFile())
                    .keyManager(
                            Path.of(properties.clientCertificateChain()).toFile(),
                            Path.of(properties.clientPrivateKey()).toFile())
                    .protocols("TLSv1.3", "TLSv1.2")
                    .build();
            var builder = NettyChannelBuilder.forTarget(properties.target()).sslContext(ssl);
            if (properties.authority() != null && !properties.authority().isBlank())
                builder.overrideAuthority(properties.authority());
            return builder.build();
        } catch (Exception ex) {
            throw new IllegalArgumentException("Unable to configure Identity gRPC TLS", ex);
        }
    }

    @Bean
    GrpcIdentityClient identityGrpcClient(ManagedChannel channel, GrpcIdentityProperties properties) {
        return new GrpcIdentityClient(
                IdentityAccessServiceGrpc.newBlockingStub(channel),
                properties.deadline(),
                properties.maxRetries(),
                properties.retryBackoff());
    }

    private static void requireFile(String value, String property) {
        if (value == null || value.isBlank() || !Files.isRegularFile(Path.of(value)))
            throw new IllegalArgumentException(property + " must point to a readable file");
    }
}

@ConfigurationProperties(prefix = "identity.grpc")
record GrpcIdentityProperties(
        String target,
        String authority,
        String trustCertificateCollection,
        String clientCertificateChain,
        String clientPrivateKey,
        java.time.Duration deadline,
        int maxRetries,
        java.time.Duration retryBackoff) {
    GrpcIdentityProperties {
        if (deadline == null) deadline = java.time.Duration.ofSeconds(2);
        if (retryBackoff == null) retryBackoff = java.time.Duration.ofMillis(50);
    }
}
