package com.tutornet.identity.adapter.in.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

import com.tutornet.contracts.identity.v1.GetAccessContextRequest;
import com.tutornet.contracts.identity.v1.GetAccessContextResponse;
import com.tutornet.identity.application.port.in.AccountOperations;
import com.tutornet.identity.application.usecase.AccountFailure;
import io.grpc.Context;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

class IdentityAccessGrpcServiceTest {
    private final AccountOperations accounts = mock(AccountOperations.class);
    private final IdentityAccessGrpcService service = new IdentityAccessGrpcService(accounts);

    @Test
    void returnsAuthoritativeAccessContext() {
        UUID userId = UUID.randomUUID();
        org.mockito.Mockito.when(accounts.accessContext(userId))
                .thenReturn(new AccountOperations.AccessContext(userId, List.of("ADMIN", "TUTOR"), true, 7));
        TestObserver observer = new TestObserver();

        service.getAccessContext(request(userId), observer);

        assertThat(observer.value)
                .isEqualTo(GetAccessContextResponse.newBuilder()
                        .setUserId(userId.toString())
                        .addAllRoles(List.of("ADMIN", "TUTOR"))
                        .setAccountEnabled(true)
                        .setVersion(7)
                        .build());
        assertThat(observer.error).isNull();
    }

    @Test
    void mapsMalformedUuidToInvalidArgument() {
        TestObserver observer = new TestObserver();

        service.getAccessContext(
                GetAccessContextRequest.newBuilder().setUserId("not-a-uuid").build(), observer);

        assertThat(Status.fromThrowable(observer.error).getCode()).isEqualTo(Status.Code.INVALID_ARGUMENT);
    }

    @Test
    void mapsMissingAccountToNotFound() {
        UUID userId = UUID.randomUUID();
        doThrow(new AccountFailure(AccountFailure.Code.NOT_FOUND))
                .when(accounts)
                .accessContext(userId);
        TestObserver observer = new TestObserver();

        service.getAccessContext(request(userId), observer);

        assertThat(Status.fromThrowable(observer.error).getCode()).isEqualTo(Status.Code.NOT_FOUND);
    }

    @Test
    void mapsDependencyFailureToUnavailable() {
        UUID userId = UUID.randomUUID();
        doThrow(new DataAccessResourceFailureException("database unavailable"))
                .when(accounts)
                .accessContext(userId);
        TestObserver observer = new TestObserver();

        service.getAccessContext(request(userId), observer);

        assertThat(Status.fromThrowable(observer.error).getCode()).isEqualTo(Status.Code.UNAVAILABLE);
        assertThat(observer.error).hasMessageContaining("Identity account lookup is temporarily unavailable.");
    }

    @Test
    void reportsUnavailableWhenBusinessOperationsAreNotLoaded() {
        IdentityAccessGrpcService unavailableService = new IdentityAccessGrpcService((AccountOperations) null);
        TestObserver observer = new TestObserver();

        unavailableService.getAccessContext(request(UUID.randomUUID()), observer);

        assertThat(Status.fromThrowable(observer.error).getCode()).isEqualTo(Status.Code.UNAVAILABLE);
    }

    @Test
    void sanitizesUnexpectedDefectsAsInternal() {
        UUID userId = UUID.randomUUID();
        doThrow(new IllegalStateException("secret database details"))
                .when(accounts)
                .accessContext(userId);
        TestObserver observer = new TestObserver();

        service.getAccessContext(request(userId), observer);

        assertThat(Status.fromThrowable(observer.error).getCode()).isEqualTo(Status.Code.INTERNAL);
        assertThat(observer.error).hasMessageContaining("Identity access-context lookup failed.");
        assertThat(observer.error).hasMessageNotContaining("secret database details");
    }

    @Test
    void preservesCancellationStatus() {
        UUID userId = UUID.randomUUID();
        TestObserver observer = new TestObserver();
        var cancelled = Context.current().withCancellation();
        cancelled.cancel(Status.DEADLINE_EXCEEDED.asRuntimeException());

        cancelled.run(() -> service.getAccessContext(request(userId), observer));

        assertThat(Status.fromThrowable(observer.error).getCode()).isEqualTo(Status.Code.DEADLINE_EXCEEDED);
    }

    private static GetAccessContextRequest request(UUID userId) {
        return GetAccessContextRequest.newBuilder().setUserId(userId.toString()).build();
    }

    private static final class TestObserver implements StreamObserver<GetAccessContextResponse> {
        private GetAccessContextResponse value;
        private StatusRuntimeException error;

        @Override
        public void onNext(GetAccessContextResponse value) {
            this.value = value;
        }

        @Override
        public void onError(Throwable throwable) {
            this.error = (StatusRuntimeException) throwable;
        }

        @Override
        public void onCompleted() {}
    }
}
