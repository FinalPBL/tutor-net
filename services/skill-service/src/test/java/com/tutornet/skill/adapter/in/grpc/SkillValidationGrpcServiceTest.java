package com.tutornet.skill.adapter.in.grpc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

import com.google.protobuf.Empty;
import com.tutornet.contracts.skill.v1.ValidateActiveSubjectGradeRequest;
import com.tutornet.skill.application.port.in.ActiveSubjectGradeValidationPort;
import io.grpc.Context;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;
import java.util.UUID;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.Test;

class SkillValidationGrpcServiceTest {
    private final ActiveSubjectGradeValidationPort validation = mock(ActiveSubjectGradeValidationPort.class);
    private final SkillValidationGrpcService service = new SkillValidationGrpcService(validation);

    @Test
    void returnsEmptyForCanonicalUuidRequest() {
        TestObserver observer = new TestObserver();
        service.validateActiveSubjectGrade(request(UUID.randomUUID(), UUID.randomUUID()), observer);
        assertThat(observer.value).isEqualTo(Empty.getDefaultInstance());
        assertThat(observer.error).isNull();
    }

    @Test
    void mapsMalformedUuidToInvalidArgumentWithoutCallingApplication() {
        TestObserver observer = new TestObserver();
        service.validateActiveSubjectGrade(
                ValidateActiveSubjectGradeRequest.newBuilder()
                        .setSubjectId("not-a-uuid")
                        .setGradeId(UUID.randomUUID().toString())
                        .build(),
                observer);
        assertThat(Status.fromThrowable(observer.error).getCode()).isEqualTo(Status.Code.INVALID_ARGUMENT);
    }

    @Test
    void mapsMalformedGradeUuidToInvalidArgument() {
        TestObserver observer = new TestObserver();
        service.validateActiveSubjectGrade(
                ValidateActiveSubjectGradeRequest.newBuilder()
                        .setSubjectId(UUID.randomUUID().toString())
                        .setGradeId("NOT-A-UUID")
                        .build(),
                observer);
        assertThat(Status.fromThrowable(observer.error).getCode()).isEqualTo(Status.Code.INVALID_ARGUMENT);
    }

    @Test
    void mapsMissingReferenceToNotFound() {
        UUID subjectId = UUID.randomUUID();
        UUID gradeId = UUID.randomUUID();
        doThrow(new com.tutornet.skill.application.usecase.ActiveSubjectGradeValidationException(
                        com.tutornet.skill.application.usecase.ActiveSubjectGradeValidationException.Reason
                                .SUBJECT_NOT_FOUND))
                .when(validation)
                .validate(
                        org.mockito.ArgumentMatchers.eq(subjectId),
                        org.mockito.ArgumentMatchers.eq(gradeId),
                        org.mockito.ArgumentMatchers.any());
        TestObserver observer = new TestObserver();
        service.validateActiveSubjectGrade(request(subjectId, gradeId), observer);
        assertThat(Status.fromThrowable(observer.error).getCode()).isEqualTo(Status.Code.NOT_FOUND);
    }

    @Test
    void mapsApplicationPreconditionToFailedPrecondition() {
        UUID subjectId = UUID.randomUUID();
        UUID gradeId = UUID.randomUUID();
        doThrow(new com.tutornet.skill.application.usecase.ActiveSubjectGradeValidationException(
                        com.tutornet.skill.application.usecase.ActiveSubjectGradeValidationException.Reason
                                .GRADE_NOT_ACTIVE))
                .when(validation)
                .validate(
                        org.mockito.ArgumentMatchers.eq(subjectId),
                        org.mockito.ArgumentMatchers.eq(gradeId),
                        org.mockito.ArgumentMatchers.any());
        TestObserver observer = new TestObserver();
        service.validateActiveSubjectGrade(request(subjectId, gradeId), observer);
        assertThat(Status.fromThrowable(observer.error).getCode()).isEqualTo(Status.Code.FAILED_PRECONDITION);
    }

    @Test
    void reportsDeadlineExceededWhenValidationObservesDeadlineExpiry() {
        assertValidationCancellation(new TimeoutException("deadline expired"), Status.Code.DEADLINE_EXCEEDED);
    }

    @Test
    void reportsCancelledWhenValidationObservesCallerCancellation() {
        assertValidationCancellation(null, Status.Code.CANCELLED);
    }

    private void assertValidationCancellation(Throwable cause, Status.Code expectedCode) {
        try (var context = Context.current().withCancellation()) {
            doAnswer(invocation -> {
                        context.cancel(cause);
                        invocation.<Runnable>getArgument(2).run();
                        return null;
                    })
                    .when(validation)
                    .validate(any(UUID.class), any(UUID.class), any(Runnable.class));
            var request = request(UUID.randomUUID(), UUID.randomUUID());
            TestObserver observer = new TestObserver();
            context.run(() -> service.validateActiveSubjectGrade(request, observer));

            assertThat(observer.value).isNull();
            assertThat(Status.fromThrowable(observer.error).getCode()).isEqualTo(expectedCode);
        }
    }

    private static ValidateActiveSubjectGradeRequest request(UUID subjectId, UUID gradeId) {
        return ValidateActiveSubjectGradeRequest.newBuilder()
                .setSubjectId(subjectId.toString())
                .setGradeId(gradeId.toString())
                .build();
    }

    private static final class TestObserver implements StreamObserver<Empty> {
        private Empty value;
        private StatusRuntimeException error;

        @Override
        public void onNext(Empty value) {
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
