package com.tutornet.profile.adapter.out.messaging;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.tutornet.profile.adapter.out.persistence.repository.SearchProfileRevisionRepository;
import com.tutornet.profile.domain.shared.ProfileChanged;
import com.tutornet.profile.platform.messaging.EventEnvelopeFactory;
import com.tutornet.profile.platform.persistence.outbox.OutboxService;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ProfileEventJournalTest {
    private final OutboxService outbox = mock(OutboxService.class);
    private final EventEnvelopeFactory factory = mock(EventEnvelopeFactory.class);
    private final SearchProfileRevisionRepository revisions = mock(SearchProfileRevisionRepository.class);

    @ParameterizedTest
    @CsvSource({"PROFILE, profile.changed", "RATE, profile.rate.changed"})
    void appendsVersionOneContractEvent(String kind, String eventType) {
        UUID userId = UUID.randomUUID();
        var journal = new ProfileEventJournal(outbox, factory, revisions, "profile.events.v1");

        journal.append(new ProfileChanged(userId, ProfileChanged.Kind.valueOf(kind)));

        verify(factory).create(eq(eventType), eq(1), isNull(), eq(Map.of("userId", userId)));
        verify(outbox).enqueue(eq("profile.events.v1"), eq(userId.toString()), isNull());
    }
}
