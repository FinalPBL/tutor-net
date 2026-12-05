package com.tutornet.profile.application.usecase;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.tutornet.profile.adapter.out.persistence.ProfileReadStore;
import com.tutornet.profile.adapter.out.persistence.entity.SearchProfileExportSessionEntity;
import com.tutornet.profile.adapter.out.persistence.repository.SearchProfileExportItemRepository;
import com.tutornet.profile.adapter.out.persistence.repository.SearchProfileExportSessionRepository;
import com.tutornet.profile.adapter.out.persistence.repository.SearchProfileRevisionRepository;
import com.tutornet.profile.application.port.out.ProfileQueries;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class ProfileSearchExportServiceTest {
    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    @Mock private ProfileReadStore db;
    @Mock private ProfileQueries profiles;
    @Mock private SearchProfileRevisionRepository revisions;
    @Mock private SearchProfileExportSessionRepository sessions;
    @Mock private SearchProfileExportItemRepository items;

    private ProfileSearchExportService service;

    @BeforeEach
    void setUp() {
        service = new ProfileSearchExportService(
                db,
                profiles,
                revisions,
                sessions,
                items,
                JsonMapper.builder().build(),
                Clock.fixed(NOW, ZoneOffset.UTC),
                java.time.Duration.ofHours(1));
    }

    @Test
    void rejectsMalformedCursorBeforeReadingSnapshotItems() {
        assertThatThrownBy(() -> service.page("PROFILE", UUID.randomUUID(), "not-a-cursor"))
                .isInstanceOf(com.tutornet.profile.application.error.ApiException.class)
                .hasMessage("Cursor must be a nonnegative ordinal");

        verify(items, never()).findTop500BySnapshotIdAndOrdinalGreaterThanOrderByOrdinalAsc(
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void rejectsExpiredDurableSnapshotBeforeReadingItems() {
        UUID snapshotId = UUID.randomUUID();
        when(sessions.findById(snapshotId))
                .thenReturn(Optional.of(new SearchProfileExportSessionEntity(snapshotId, NOW.minusSeconds(1))));

        assertThatThrownBy(() -> service.page("PROFILE", snapshotId, null))
                .isInstanceOf(com.tutornet.profile.application.error.ApiException.class)
                .hasMessage("Snapshot expired");

        verify(items, never()).findTop500BySnapshotIdAndOrdinalGreaterThanOrderByOrdinalAsc(
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.anyInt());
    }

    @Test
    void exportEnvelopeContainsStableIdRevisionAndSnapshot() {
        UUID userId = UUID.randomUUID();
        var envelope = ProfileSearchExportService.snapshotEnvelope(userId, 7, Map.of("visible", true));

        org.assertj.core.api.Assertions.assertThat(envelope)
                .containsEntry("id", userId)
                .containsEntry("revision", 7L)
                .containsEntry("snapshot", Map.of("visible", true));
    }
}
