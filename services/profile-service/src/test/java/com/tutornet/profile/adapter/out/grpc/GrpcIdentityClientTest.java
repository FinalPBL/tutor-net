package com.tutornet.profile.adapter.out.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

import com.tutornet.contracts.identity.v1.GetAccessContextResponse;
import com.tutornet.contracts.identity.v1.IdentityAccessServiceGrpc;
import com.tutornet.profile.application.error.ApiException;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class GrpcIdentityClientTest {
    private final UUID userId = UUID.fromString("123e4567-e89b-12d3-a456-426614174000");

    @Test
    void preservesCanonicalAccessContextFields() {
        var stub = mock(IdentityAccessServiceGrpc.IdentityAccessServiceBlockingStub.class);
        when(stub.withDeadlineAfter(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(stub);
        when(stub.getAccessContext(org.mockito.ArgumentMatchers.any()))
                .thenReturn(GetAccessContextResponse.newBuilder()
                        .setUserId(userId.toString())
                        .addRoles("LEARNER")
                        .setAccountEnabled(true)
                        .setVersion(7)
                        .build());

        var context = new GrpcIdentityClient(stub, Duration.ofSeconds(2)).fetch(userId);

        assertThat(context.userId()).isEqualTo(userId);
        assertThat(context.roles()).containsExactly("LEARNER");
        assertThat(context.accountEnabled()).isTrue();
        assertThat(context.version()).isEqualTo(7L);
    }

    @Test
    void mapsMissingAccountToResourceNotFound() {
        var stub = mock(IdentityAccessServiceGrpc.IdentityAccessServiceBlockingStub.class);
        when(stub.withDeadlineAfter(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(stub);
        when(stub.getAccessContext(org.mockito.ArgumentMatchers.any()))
                .thenThrow(io.grpc.Status.NOT_FOUND.asRuntimeException());

        assertThatThrownBy(() -> new GrpcIdentityClient(stub, Duration.ofSeconds(2)).fetch(userId))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> {
                    var api = (ApiException) error;
                    assertThat(api.status).isEqualTo(404);
                    assertThat(api.code).isEqualTo("RESOURCE_NOT_FOUND");
                });
    }

    @Test
    void mapsUnavailableAndInvalidResponsesToDependencyFailure() {
        var stub = mock(IdentityAccessServiceGrpc.IdentityAccessServiceBlockingStub.class);
        when(stub.withDeadlineAfter(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(stub);
        when(stub.getAccessContext(org.mockito.ArgumentMatchers.any()))
                .thenThrow(io.grpc.Status.UNAVAILABLE.asRuntimeException());

        assertThatThrownBy(() -> new GrpcIdentityClient(stub, Duration.ofSeconds(2)).fetch(userId))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> {
                    var api = (ApiException) error;
                    assertThat(api.status).isEqualTo(503);
                    assertThat(api.code).isEqualTo("DEPENDENCY_UNAVAILABLE");
                });
    }

    @Test
    void retriesTransientUnavailableAtMostConfiguredLimit() {
        var stub = mock(IdentityAccessServiceGrpc.IdentityAccessServiceBlockingStub.class);
        when(stub.withDeadlineAfter(org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(stub);
        when(stub.getAccessContext(org.mockito.ArgumentMatchers.any()))
                .thenThrow(io.grpc.Status.UNAVAILABLE.asRuntimeException())
                .thenThrow(io.grpc.Status.DEADLINE_EXCEEDED.asRuntimeException())
                .thenReturn(GetAccessContextResponse.newBuilder()
                        .setUserId(userId.toString())
                        .addRoles("LEARNER")
                        .setAccountEnabled(true)
                        .setVersion(7)
                        .build());

        var context = new GrpcIdentityClient(stub, Duration.ofSeconds(2), 2, Duration.ZERO).fetch(userId);

        assertThat(context.accountEnabled()).isTrue();
        org.mockito.Mockito.verify(stub, times(3)).getAccessContext(org.mockito.ArgumentMatchers.any());
    }
}
