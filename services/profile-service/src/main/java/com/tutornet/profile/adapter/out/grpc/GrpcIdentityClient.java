package com.tutornet.profile.adapter.out.grpc;

import com.tutornet.contracts.identity.v1.GetAccessContextRequest;
import com.tutornet.contracts.identity.v1.GetAccessContextResponse;
import com.tutornet.contracts.identity.v1.IdentityAccessServiceGrpc;
import com.tutornet.profile.application.error.ApiException;
import com.tutornet.profile.application.port.out.IdentityClient;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import java.time.Duration;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

@ConditionalOnProperty(name = "identity.transport", havingValue = "grpc")
public final class GrpcIdentityClient implements IdentityClient {
    private final IdentityAccessServiceGrpc.IdentityAccessServiceBlockingStub stub;
    private final Duration deadline;
    private final int maxRetries;
    private final Duration retryBackoff;

    public GrpcIdentityClient(IdentityAccessServiceGrpc.IdentityAccessServiceBlockingStub stub, Duration deadline) {
        this(stub, deadline, 0, Duration.ZERO);
    }

    public GrpcIdentityClient(
            IdentityAccessServiceGrpc.IdentityAccessServiceBlockingStub stub,
            Duration deadline,
            int maxRetries,
            Duration retryBackoff) {
        if (stub == null || deadline == null || deadline.isZero() || deadline.isNegative())
            throw new IllegalArgumentException("Identity gRPC client requires a positive deadline");
        if (maxRetries < 0 || maxRetries > 2) throw new IllegalArgumentException("Identity gRPC retries must be 0..2");
        if (retryBackoff == null || retryBackoff.isNegative())
            throw new IllegalArgumentException("Identity gRPC retry backoff must be non-negative");
        this.stub = stub;
        this.deadline = deadline;
        this.maxRetries = maxRetries;
        this.retryBackoff = retryBackoff;
    }

    @Override
    public AccessContext fetch(UUID userId) {
        String canonicalUserId = canonical(userId);
        long deadlineNanos = System.nanoTime() + deadline.toNanos();
        for (int attempt = 0; ; attempt++) {
            long remainingNanos = deadlineNanos - System.nanoTime();
            if (remainingNanos <= 0) throw unavailable();
            try {
                long remainingMillis = Math.max(1, TimeUnit.NANOSECONDS.toMillis(remainingNanos));
                var response = stub.withDeadlineAfter(remainingMillis, TimeUnit.MILLISECONDS)
                        .getAccessContext(GetAccessContextRequest.newBuilder()
                                .setUserId(canonicalUserId)
                                .build());
                return validate(userId, response);
            } catch (StatusRuntimeException ex) {
                if (ex.getStatus().getCode() == Status.Code.NOT_FOUND) throw ApiException.missing();
                if (!isRetryable(ex.getStatus().getCode()) || attempt >= maxRetries) throw unavailable();
                backoff(deadlineNanos, attempt);
            } catch (ApiException ex) {
                throw ex;
            } catch (Exception ex) {
                throw unavailable();
            }
        }
    }

    private void backoff(long deadlineNanos, int attempt) {
        if (retryBackoff.isZero()) return;
        long exponentialNanos = retryBackoff.toNanos() * (1L << Math.min(attempt, 1));
        long remainingNanos = deadlineNanos - System.nanoTime();
        long sleepNanos = Math.min(exponentialNanos, Math.max(0, remainingNanos / 2));
        if (sleepNanos <= 0) return;
        try {
            TimeUnit.NANOSECONDS.sleep(sleepNanos);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw unavailable();
        }
    }

    private static boolean isRetryable(Status.Code code) {
        return code == Status.Code.UNAVAILABLE || code == Status.Code.DEADLINE_EXCEEDED;
    }

    private static AccessContext validate(UUID requested, GetAccessContextResponse response) {
        if (response == null
                || !canonical(requested).equals(response.getUserId())
                || response.getRolesList().stream().anyMatch(role -> role == null || role.isBlank())
                || response.getVersion() < 0) throw unavailable();
        return new AccessContext(
                requested, Set.copyOf(response.getRolesList()), response.getAccountEnabled(), response.getVersion());
    }

    private static String canonical(UUID value) {
        if (value == null) throw new IllegalArgumentException("userId is required");
        var text = value.toString();
        if (!text.equals(text.toLowerCase(Locale.ROOT))) throw new IllegalArgumentException("userId is not canonical");
        return text;
    }

    private static ApiException unavailable() {
        return new ApiException(503, "DEPENDENCY_UNAVAILABLE", "Identity is unavailable");
    }
}
