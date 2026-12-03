package com.tutornet.messaging.adapter.out.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import org.springframework.dao.TransientDataAccessResourceException;
import org.junit.jupiter.api.Test;

class FirestoreDispatchRecoveryTest {

    @Test
    void durableOutboxHandoffDoesNotClaimKafkaPublication() {
        assertThat(FirestoreDispatchRecovery.successfulTimestampField("OUTBOXED"))
                .isEqualTo("outboxedAt");
        assertThat(FirestoreDispatchRecovery.successfulTimestampField("PUBLISHED"))
                .isEqualTo("publishedAt");
        assertThat(FirestoreDispatchRecovery.successfulTimestampField("DEAD")).isNull();
    }

    @Test
    void transientPostgresHandoffFailureRemainsRetryableAfterConfiguredAttempts() {
        var failure = new IllegalStateException(
                "Could not serialize outbox event",
                new TransientDataAccessResourceException("database temporarily unavailable"));

        assertThat(FirestoreDispatchRecovery.failureStatus(failure, 5, 5)).isEqualTo("FAILED");
        assertThat(FirestoreDispatchRecovery.failureStatus(new IllegalArgumentException("bad payload"), 5, 5))
                .isEqualTo("DEAD");
    }
}
