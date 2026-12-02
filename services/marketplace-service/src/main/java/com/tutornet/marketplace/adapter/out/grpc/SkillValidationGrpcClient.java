package com.tutornet.marketplace.adapter.out.grpc;

import com.tutornet.contracts.skill.v1.SkillValidationServiceGrpc;
import com.tutornet.contracts.skill.v1.ValidateActiveSubjectGradeRequest;
import com.tutornet.marketplace.application.port.out.ActiveSubjectGradeValidationPort;
import com.tutornet.marketplace.domain.DomainException;
import com.tutornet.marketplace.platform.configuration.SkillGrpcClientProperties;
import com.tutornet.marketplace.platform.web.error.InfrastructureException;
import io.grpc.ManagedChannel;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.netty.shaded.io.grpc.netty.GrpcSslContexts;
import io.grpc.netty.shaded.io.grpc.netty.NettyChannelBuilder;
import java.io.IOException;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

public final class SkillValidationGrpcClient implements ActiveSubjectGradeValidationPort, AutoCloseable {
    private final ManagedChannel channel;
    private final SkillValidationServiceGrpc.SkillValidationServiceBlockingStub stub;
    private final SkillGrpcClientProperties properties;

    public SkillValidationGrpcClient(SkillGrpcClientProperties properties) {
        this(buildChannel(properties), properties);
    }

    SkillValidationGrpcClient(
            SkillValidationServiceGrpc.SkillValidationServiceBlockingStub stub, SkillGrpcClientProperties properties) {
        this.channel = null;
        this.stub = stub;
        this.properties = properties;
    }

    private SkillValidationGrpcClient(ManagedChannel channel, SkillGrpcClientProperties properties) {
        this.channel = channel;
        this.stub = SkillValidationServiceGrpc.newBlockingStub(channel);
        this.properties = properties;
    }

    @Override
    public void validate(UUID subjectId, UUID gradeId) {
        ValidateActiveSubjectGradeRequest request = ValidateActiveSubjectGradeRequest.newBuilder()
                .setSubjectId(subjectId.toString())
                .setGradeId(gradeId.toString())
                .build();
        int attempts = 0;
        while (true) {
            try {
                stub.withDeadlineAfter(properties.deadline().toMillis(), TimeUnit.MILLISECONDS)
                        .validateActiveSubjectGrade(request);
                return;
            } catch (StatusRuntimeException ex) {
                Status.Code code = ex.getStatus().getCode();
                if (isTransient(code) && attempts++ < properties.maxRetries()) {
                    pauseBeforeRetry(attempts);
                    continue;
                }
                throw mapped(ex);
            } catch (RuntimeException ex) {
                throw new InfrastructureException("Skill validation failed", ex);
            }
        }
    }

    /** 100 ms, then 200 ms: gives a struggling Skill a moment instead of retrying instantly. */
    private static void pauseBeforeRetry(int attempt) {
        try {
            Thread.sleep(100L << (attempt - 1));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new InfrastructureException("Skill validation interrupted", ex);
        }
    }

    private static boolean isTransient(Status.Code code) {
        return code == Status.Code.UNAVAILABLE || code == Status.Code.DEADLINE_EXCEEDED;
    }

    private static RuntimeException mapped(StatusRuntimeException ex) {
        return switch (ex.getStatus().getCode()) {
            case INVALID_ARGUMENT, NOT_FOUND, FAILED_PRECONDITION ->
                DomainException.invalid("skill", "Subject and grade must both be active Skill resources");
            default -> new InfrastructureException("Skill validation failed", ex);
        };
    }

    private static ManagedChannel buildChannel(SkillGrpcClientProperties p) {
        try {
            var ssl = GrpcSslContexts.forClient()
                    .trustManager(Path.of(p.trustCertificateCollection()).toFile())
                    .keyManager(
                            Path.of(p.certificateChain()).toFile(),
                            Path.of(p.privateKey()).toFile())
                    .protocols("TLSv1.3", "TLSv1.2")
                    .build();
            var builder = NettyChannelBuilder.forTarget(p.target()).sslContext(ssl);
            if (p.authority() != null && !p.authority().isBlank()) builder.overrideAuthority(p.authority());
            return builder.build();
        } catch (IOException | RuntimeException ex) {
            throw new InfrastructureException("Unable to initialize secured Skill gRPC client", ex);
        }
    }

    @Override
    public void close() {
        if (channel != null) {
            channel.shutdown();
            try {
                channel.awaitTermination(2, TimeUnit.SECONDS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                channel.shutdownNow();
            }
        }
    }
}
