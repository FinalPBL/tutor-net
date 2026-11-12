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

    public GrpcIdentityClient(IdentityAccessServiceGrpc.IdentityAccessServiceBlockingStub stub, Duration deadline) {
        if (stub == null || deadline == null || deadline.isZero() || deadline.isNegative())
            throw new IllegalArgumentException("Identity gRPC client requires a positive deadline");
        this.stub = stub;
        this.deadline = deadline;
    }

    @Override
    public AccessContext fetch(UUID userId) {
        try {
            var response = stub.withDeadlineAfter(deadline.toMillis(), TimeUnit.MILLISECONDS)
                    .getAccessContext(GetAccessContextRequest.newBuilder()
                            .setUserId(canonical(userId))
                            .build());
            return validate(userId, response);
        } catch (StatusRuntimeException ex) {
            if (ex.getStatus().getCode() == Status.Code.NOT_FOUND) throw ApiException.missing();
            throw unavailable();
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw unavailable();
        }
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
