package com.tutornet.skill.platform.grpc;

import com.tutornet.skill.adapter.in.grpc.SkillValidationGrpcService;
import com.tutornet.skill.platform.web.error.ConfigurationException;
import io.grpc.Attributes;
import io.grpc.ForwardingServerCall;
import io.grpc.Grpc;
import io.grpc.Metadata;
import io.grpc.Server;
import io.grpc.ServerCall;
import io.grpc.ServerCallHandler;
import io.grpc.ServerInterceptor;
import io.grpc.ServerInterceptors;
import io.grpc.Status;
import io.grpc.netty.shaded.io.grpc.netty.GrpcSslContexts;
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder;
import io.grpc.netty.shaded.io.netty.handler.ssl.ClientAuth;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.cert.X509Certificate;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import javax.net.ssl.SSLSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.availability.AvailabilityChangeEvent;
import org.springframework.boot.availability.ReadinessState;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(GrpcServerProperties.class)
public class GrpcServerConfiguration {
    @Bean
    GrpcServerLifecycle grpcServerLifecycle(
            GrpcServerProperties properties,
            SkillValidationGrpcService service,
            GrpcServerMetrics metrics,
            ApplicationEventPublisher events) {
        return new GrpcServerLifecycle(properties, service, metrics, events);
    }

    @Bean
    GrpcServerMetrics grpcServerMetrics(io.micrometer.core.instrument.MeterRegistry registry) {
        return new GrpcServerMetrics(registry);
    }

    static final class GrpcServerLifecycle implements org.springframework.context.SmartLifecycle {
        private static final Logger log = LoggerFactory.getLogger(GrpcServerLifecycle.class);
        private final GrpcServerProperties properties;
        private final SkillValidationGrpcService service;
        private final GrpcServerMetrics metrics;
        private final ApplicationEventPublisher events;
        private volatile Server server;
        private volatile boolean running;

        GrpcServerLifecycle(
                GrpcServerProperties properties,
                SkillValidationGrpcService service,
                GrpcServerMetrics metrics,
                ApplicationEventPublisher events) {
            this.properties = properties;
            this.service = service;
            this.metrics = metrics;
            this.events = events;
        }

        @Override
        public void start() {
            if (!properties.enabled()) return;
            validate(properties);
            try {
                var ssl = GrpcSslContexts.forServer(
                                Path.of(properties.certificateChain()).toFile(),
                                Path.of(properties.privateKey()).toFile())
                        .trustManager(
                                Path.of(properties.trustCertificateCollection()).toFile())
                        .clientAuth(ClientAuth.REQUIRE)
                        .protocols("TLSv1.3", "TLSv1.2")
                        .build();
                server = NettyServerBuilder.forPort(properties.port())
                        .sslContext(ssl)
                        .addService(ServerInterceptors.intercept(
                                service, new AuthorizationInterceptor(properties, metrics)))
                        .build()
                        .start();
                running = true;
                AvailabilityChangeEvent.publish(events, this, ReadinessState.ACCEPTING_TRAFFIC);
                log.info("gRPC private listener started on port {}", properties.port());
            } catch (IOException ex) {
                running = false;
                AvailabilityChangeEvent.publish(events, this, ReadinessState.REFUSING_TRAFFIC);
                throw new ConfigurationException("Unable to start the secured gRPC listener.");
            }
        }

        @Override
        public void stop() {
            Server current = server;
            if (current == null) return;
            current.shutdown();
            try {
                if (!current.awaitTermination(
                        properties.shutdownTimeout().toMillis(), java.util.concurrent.TimeUnit.MILLISECONDS)) {
                    current.shutdownNow();
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                current.shutdownNow();
            } finally {
                running = false;
                AvailabilityChangeEvent.publish(events, this, ReadinessState.REFUSING_TRAFFIC);
            }
        }

        @Override
        public boolean isRunning() {
            return running;
        }

        @Override
        public int getPhase() {
            return Integer.MAX_VALUE;
        }

        @Override
        public boolean isAutoStartup() {
            return true;
        }

        @Override
        public void stop(Runnable callback) {
            stop();
            callback.run();
        }

        private static void validate(GrpcServerProperties p) {
            if (p.port() <= 0
                    || p.port() > 65535
                    || p.shutdownTimeout() == null
                    || p.shutdownTimeout().isNegative()
                    || p.shutdownTimeout().isZero())
                throw new ConfigurationException("Invalid gRPC listener configuration.");
            for (String file : new String[] {p.certificateChain(), p.privateKey(), p.trustCertificateCollection()}) {
                if (file == null || file.isBlank() || !Files.isRegularFile(Path.of(file)))
                    throw new ConfigurationException("gRPC TLS material is required when the listener is enabled.");
            }
            if (allowedClientIdentities(p.allowedClientIdentity()).isEmpty())
                throw new ConfigurationException("gRPC client identity is required when the listener is enabled.");
        }
    }

    static Set<String> allowedClientIdentities(String configured) {
        if (configured == null || configured.isBlank()) return Set.of();
        Set<String> identities = Arrays.stream(configured.split(",", -1))
                .map(String::trim)
                .collect(Collectors.toUnmodifiableSet());
        if (identities.stream().anyMatch(String::isBlank)) {
            throw new ConfigurationException("gRPC client identity entries must not be blank.");
        }
        return identities;
    }

    public static final class AuthorizationInterceptor implements ServerInterceptor {
        private final GrpcServerProperties properties;
        private final GrpcServerMetrics metrics;

        public AuthorizationInterceptor(GrpcServerProperties properties, GrpcServerMetrics metrics) {
            this.properties = properties;
            this.metrics = metrics;
        }

        @Override
        public <ReqT, RespT> ServerCall.Listener<ReqT> interceptCall(
                ServerCall<ReqT, RespT> call, Metadata headers, ServerCallHandler<ReqT, RespT> next) {
            String identity = certificateIdentity(call.getAttributes());
            if (!allowedClientIdentities(properties.allowedClientIdentity()).contains(identity)) {
                metrics.authorizationFailure();
                call.close(Status.PERMISSION_DENIED.withDescription("Caller is not authorized."), new Metadata());
                return new ServerCall.Listener<>() {};
            }
            long started = System.nanoTime();
            ServerCall<ReqT, RespT> observed = new ForwardingServerCall.SimpleForwardingServerCall<>(call) {
                @Override
                public void close(Status status, Metadata trailers) {
                    metrics.request(
                            call.getMethodDescriptor().getFullMethodName(),
                            status.getCode().name(),
                            System.nanoTime() - started,
                            identity);
                    super.close(status, trailers);
                }
            };
            return next.startCall(observed, headers);
        }

        private static String certificateIdentity(Attributes attributes) {
            SSLSession session = attributes.get(Grpc.TRANSPORT_ATTR_SSL_SESSION);
            if (session == null) return null;
            try {
                X509Certificate certificate = (X509Certificate) session.getPeerCertificates()[0];
                return (certificate.getSubjectAlternativeNames() == null
                                ? java.util.List.<java.util.List<?>>of()
                                : certificate.getSubjectAlternativeNames())
                        .stream()
                                .filter(entry ->
                                        entry.size() > 1 && Integer.valueOf(6).equals(entry.get(0)))
                                .map(entry -> String.valueOf(entry.get(1)))
                                .findFirst()
                                .orElse(null);
            } catch (Exception ex) {
                return null;
            }
        }
    }
}
