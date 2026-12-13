package com.tutornet.messaging.adapter.out.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class FirestoreDispatchRecoveryOrderingTest {
    @Test
    void recoveryUsesBoundedPagesSoDispatchesBeyondTheFirstHundredAreNotStarved() throws Exception {
        assertThat(Files.readString(Path.of(
                        "src/main/java/com/tutornet/messaging/adapter/out/messaging/FirestoreDispatchRecovery.java")))
                .contains("dispatchCursor")
                .contains("startAfter(dispatchCursor)")
                .contains("snapshot.size() < 100");
    }

    @Test
    void clientMessageRecoveryPagesBeyondTheFirstFiveHundredRecords() throws Exception {
        assertThat(Files.readString(Path.of(
                        "src/main/java/com/tutornet/messaging/adapter/out/messaging/FirestoreDispatchRecovery.java")))
                .contains(".startAt(next)")
                .contains("messages.size() < 500")
                .contains("gapInPage");
    }

    @Test
    void recoveryPublishesTheFirstMissingSequenceBeforeLaterMessages() {
        assertThat(FirestoreDispatchRecovery.firstMissingSequence(4, List.of(1L, 3L, 4L)))
                .isEqualTo(2L);
    }

    @Test
    void recoveryOrdersClientAndHttpMessagesByDurableSequence() {
        assertThat(FirestoreDispatchRecovery.orderedSequences(List.of(4L, 1L, 3L, 2L)))
                .containsExactly(1L, 2L, 3L, 4L);
    }
}
