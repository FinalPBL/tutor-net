package com.tutornet.marketplace.adapter.out.grpc;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.tutornet.contracts.skill.v1.SkillValidationServiceGrpc;
import com.tutornet.marketplace.domain.DomainException;
import com.tutornet.marketplace.platform.configuration.SkillGrpcClientProperties;
import com.tutornet.marketplace.platform.web.error.InfrastructureException;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SkillValidationGrpcClientTest {
    private static final SkillGrpcClientProperties PROPERTIES = new SkillGrpcClientProperties(
            true, "skill-service:9090", "", "", "", "", "client", Duration.ofSeconds(2), 2);

    @Test
    void mapsValidationStatusesToUnprocessableDomainErrors() {
        var stub = mock(SkillValidationServiceGrpc.SkillValidationServiceBlockingStub.class);
        when(stub.withDeadlineAfter(anyLong(), any())).thenReturn(stub);
        when(stub.validateActiveSubjectGrade(any())).thenThrow(Status.NOT_FOUND.asRuntimeException());

        assertThatThrownBy(() -> client(stub).validate(UUID.randomUUID(), UUID.randomUUID()))
                .isInstanceOf(DomainException.class)
                .extracting("code")
                .isEqualTo("VALIDATION_FAILED");
    }

    @Test
    void retriesOnlyTransientFailuresAndStopsAfterTwoRetries() {
        var stub = mock(SkillValidationServiceGrpc.SkillValidationServiceBlockingStub.class);
        when(stub.withDeadlineAfter(anyLong(), any())).thenReturn(stub);
        when(stub.validateActiveSubjectGrade(any()))
                .thenThrow(Status.UNAVAILABLE.asRuntimeException())
                .thenThrow(Status.DEADLINE_EXCEEDED.asRuntimeException())
                .thenThrow(Status.UNAVAILABLE.asRuntimeException());

        assertThatThrownBy(() -> client(stub).validate(UUID.randomUUID(), UUID.randomUUID()))
                .isInstanceOf(InfrastructureException.class);
        verify(stub, times(3)).validateActiveSubjectGrade(any());
    }

    @Test
    void doesNotRetryPermanentFailures() {
        var stub = mock(SkillValidationServiceGrpc.SkillValidationServiceBlockingStub.class);
        when(stub.withDeadlineAfter(anyLong(), any())).thenReturn(stub);
        when(stub.validateActiveSubjectGrade(any())).thenThrow(new StatusRuntimeException(Status.PERMISSION_DENIED));

        assertThatThrownBy(() -> client(stub).validate(UUID.randomUUID(), UUID.randomUUID()))
                .isInstanceOf(InfrastructureException.class);
        verify(stub).validateActiveSubjectGrade(any());
    }

    private static SkillValidationGrpcClient client(
            SkillValidationServiceGrpc.SkillValidationServiceBlockingStub stub) {
        return new SkillValidationGrpcClient(stub, PROPERTIES);
    }
}
