package com.tutornet.messaging.adapter.out.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class FirestoreMessageDispatchReconcilerTest {

    @Test
    void clientMessageWithoutDispatchIsSelectedAtTheHeadAndThenTheNextSequence() {
        var reconciler = new FirestoreMessageDispatchReconciler();
        var messages = List.of(
                new FirestoreMessageDispatchReconciler.MessageRecord("c1", "m2", 2L),
                new FirestoreMessageDispatchReconciler.MessageRecord("c1", "m1", 1L));

        assertThat(reconciler.reconcile(messages, Set.of(), 2L))
                .extracting(FirestoreMessageDispatchReconciler.DispatchCandidate::messageId)
                .containsExactly("m1", "m2");
    }

    @Test
    void aSequenceGapBlocksLaterMessagesAndRetryKeepsDeterministicEventIdentity() {
        var reconciler = new FirestoreMessageDispatchReconciler();
        var firstMessage = new FirestoreMessageDispatchReconciler.MessageRecord("c1", "m1", 1L);
        var later = new FirestoreMessageDispatchReconciler.MessageRecord("c1", "m2", 2L);

        assertThat(reconciler.reconcile(List.of(later), Set.of(), 2L)).isEmpty();
        var first = reconciler.reconcile(List.of(firstMessage, later), Set.of("m1"), 2L);
        var retry = reconciler.reconcile(List.of(firstMessage, later), Set.of("m1"), 2L);
        assertThat(first).isEqualTo(retry);
        assertThat(first)
                .singleElement()
                .extracting(FirestoreMessageDispatchReconciler.DispatchCandidate::eventId)
                .isEqualTo(reconciler.eventId("c1", "m2"));
    }

    @Test
    void reconciliationDeduplicatesMessageIdsAndIgnoresRecordsAboveRoomHighWater() {
        var reconciler = new FirestoreMessageDispatchReconciler();
        var duplicate = new FirestoreMessageDispatchReconciler.MessageRecord("c1", "m1", 1L);
        var beyondHighWater = new FirestoreMessageDispatchReconciler.MessageRecord("c1", "m3", 3L);

        assertThat(reconciler.reconcile(List.of(duplicate, duplicate, beyondHighWater), Set.of(), 1L))
                .extracting(FirestoreMessageDispatchReconciler.DispatchCandidate::messageId)
                .containsExactly("m1");
    }
}
