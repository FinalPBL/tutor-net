package com.tutornet.marketplace.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class QuotaCompensationJpaEntityTest {
    @Test
    void expiredAttemptCannotMarkRemoteConsumptionAfterRecoveryClaimsTheIntent() {
        Instant start = Instant.parse("2026-01-01T00:00:00Z");
        var intent = new QuotaCompensationJpaEntity(
                UUID.randomUUID(), UUID.randomUUID(), "OPPORTUNITY", UUID.randomUUID(), start);
        UUID staleToken = intent.attemptToken();

        intent.claim(start.plusSeconds(301));

        assertThatThrownBy(() -> intent.markRemoteConsumed(staleToken, start.plusSeconds(302)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Quota compensation attempt is no longer current");
    }
}
