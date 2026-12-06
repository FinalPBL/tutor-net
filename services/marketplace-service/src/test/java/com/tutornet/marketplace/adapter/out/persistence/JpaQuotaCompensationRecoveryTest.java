package com.tutornet.marketplace.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.util.ReflectionTestUtils.getField;

import com.tutornet.marketplace.application.port.out.QuotaEntitlementPort;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.transaction.PlatformTransactionManager;

class JpaQuotaCompensationRecoveryTest {
    private static final Instant START = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant RECOVERY = START.plusSeconds(300);
    private static final String RESOURCE_TYPE = "MARKETPLACE_REQUEST";

    private final UUID userId = UUID.randomUUID();
    private final UUID requestId = UUID.randomUUID();
    private final UUID resourceId = UUID.randomUUID();
    private final QuotaCompensationJpaEntity row =
            new QuotaCompensationJpaEntity(userId, requestId, RESOURCE_TYPE, resourceId, START);
    private final QuotaCompensationRepository repository = mock(QuotaCompensationRepository.class);
    private final QuotaEntitlementPort quota = mock(QuotaEntitlementPort.class);
    private final JpaQuotaCompensationRecovery recovery =
            new JpaQuotaCompensationRecovery(repository, quota, mock(PlatformTransactionManager.class));

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void reschedulesFailedRefundWithoutReleasingItsLease(boolean throwsFailure) {
        selectRowForRecovery();
        when(quota.compensate(userId, requestId, RESOURCE_TYPE, resourceId)).thenAnswer(call -> {
            if (throwsFailure) throw new IllegalStateException("Subscription unavailable");
            return false;
        });

        recovery.recoverForUser(userId, RECOVERY);

        assertThat(getField(row, "nextAttemptAt")).isEqualTo(RECOVERY.plusSeconds(5));
        assertThat(getField(row, "attempts")).isEqualTo(1);
        assertThat(row.getStatus()).isEqualTo(QuotaCompensationJpaEntity.Status.PENDING);
        assertThat(row.leaseActive(RECOVERY.plusSeconds(299))).isTrue();
        assertThat(row.leaseActive(RECOVERY.plusSeconds(300))).isFalse();
    }

    @Test
    void staleFailureCannotRescheduleTheNewClaim() {
        selectRowForRecovery();
        when(quota.compensate(userId, requestId, RESOURCE_TYPE, resourceId)).thenAnswer(call -> {
            row.claim(RECOVERY.plusSeconds(300));
            return false;
        });

        recovery.recoverForUser(userId, RECOVERY);

        assertThat(getField(row, "nextAttemptAt")).isEqualTo(START);
        assertThat(getField(row, "attempts")).isEqualTo(0);
        assertThat(row.leaseActive(RECOVERY.plusSeconds(599))).isTrue();
    }

    private void selectRowForRecovery() {
        when(repository.findRecoveryCandidates(
                        eq(userId), eq(QuotaCompensationJpaEntity.Status.PENDING), eq(RECOVERY), any()))
                .thenReturn(List.of(row));
        when(repository.findForUpdateByUserIdAndRequestIdAndResourceTypeAndResourceId(
                        userId, requestId, RESOURCE_TYPE, resourceId))
                .thenReturn(Optional.of(row));
    }
}
