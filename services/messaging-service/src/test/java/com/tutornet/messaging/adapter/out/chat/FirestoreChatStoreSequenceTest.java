package com.tutornet.messaging.adapter.out.chat;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class FirestoreChatStoreSequenceTest {

    @Test
    void sequenceAllocationStartsAtOneAndAdvancesMonotonically() {
        assertThat(FirestoreChatStore.nextSequence(null)).isEqualTo(1L);
        assertThat(FirestoreChatStore.nextSequence(7L)).isEqualTo(8L);
    }

    @Test
    void immutablePayloadComparisonDistinguishesRetryFromConflict() {
        assertThat(FirestoreChatStore.sameImmutablePayload("learner", "hello", "learner", "hello"))
                .isTrue();
        assertThat(FirestoreChatStore.sameImmutablePayload("learner", "hello", "learner", "edited"))
                .isFalse();
    }
}
