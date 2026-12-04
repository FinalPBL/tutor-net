package com.tutornet.profile.adapter.out.messaging;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tutornet.profile.domain.shared.ProfileChanged;
import com.tutornet.profile.platform.web.error.ConfigurationException;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class NoopEventJournalTest {

    @Test
    void appendFailsInsteadOfDiscardingAnEvent() {
        var journal = new NoopEventJournal();

        assertThatThrownBy(() -> journal.append(new ProfileChanged(UUID.randomUUID(), ProfileChanged.Kind.PROFILE)))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("platform.messaging.outbox.enabled=true");
    }

    @Test
    void searchSnapshotAppendFailsInsteadOfDiscardingAnEvent() {
        var journal = new NoopEventJournal();

        assertThatThrownBy(() -> journal.appendSearchSnapshot(null))
                .isInstanceOf(ConfigurationException.class)
                .hasMessageContaining("platform.messaging.outbox.enabled=true");
    }
}
