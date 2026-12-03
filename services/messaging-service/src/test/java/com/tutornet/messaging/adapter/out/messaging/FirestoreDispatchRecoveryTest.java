package com.tutornet.messaging.adapter.out.messaging;

import static org.assertj.core.api.Assertions.assertThat;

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
}
