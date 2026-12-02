package com.tutornet.search.feature;

import static com.tutornet.search.support.SearchFixtures.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.tutornet.search.application.SearchFailure;
import com.tutornet.search.application.port.out.*;
import com.tutornet.search.application.usecase.*;
import com.tutornet.search.domain.*;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class OwnerModeTest {
    private final SearchIndex index = mock(SearchIndex.class);
    private final RebuildStore jobs = mock(RebuildStore.class);
    private final ProjectionSnapshots snapshots = mock(ProjectionSnapshots.class);

    @Test
    void defaultModeDoesNotFetchOwners() {
        var operations = new ProjectionUseCase(index, jobs, snapshots, Set.of());
        assertThatThrownBy(() -> operations.refreshSkills(TUTOR)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> operations.refreshProfile(TUTOR)).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(index, jobs, snapshots);
    }

    @Test
    void legacySkillCannotMixDraftRevisionsOrPretendToSupportFullRebuild() {
        var operations = new ProjectionUseCase(index, jobs, snapshots, Set.of(ProjectionSource.SKILLS));
        var skills = changes().stream()
                .filter(c -> c.source() == ProjectionSource.SKILLS)
                .findFirst()
                .orElseThrow();
        assertThatThrownBy(() -> operations.apply(skills)).isInstanceOf(IllegalArgumentException.class);
        var rebuild = new RebuildUseCase(jobs, index, snapshots, UUID::randomUUID, Set.of(ProjectionSource.SKILLS));
        assertThatThrownBy(() -> rebuild.start(IndexType.TUTORS))
                .isInstanceOfSatisfying(
                        SearchFailure.class, e -> assertThat(e.code()).isEqualTo("SKILL_EXPORT_VERSION_REQUIRED"));
        verifyNoInteractions(index, jobs, snapshots);
    }

    @Test
    void eventCarriedOwnersWriteOnlyWhenEnabledAndBlockUnversionedRebuild() {
        var disabled = new ProjectionUseCase(index, jobs, snapshots, Set.of());
        var reputation = new ProjectionData.Reputation(null, 0);
        var withdrawn = new ProjectionData.Opportunity("DELETED", null, null, null, null, null, null, null, null, null);
        assertThatThrownBy(() -> disabled.replaceReputation(TUTOR, reputation))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> disabled.replaceOpportunity(TUTOR, withdrawn))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(index, jobs, snapshots);

        var rebuild = new RebuildUseCase(
                jobs,
                index,
                snapshots,
                UUID::randomUUID,
                Set.of(ProjectionSource.REPUTATION, ProjectionSource.OPPORTUNITY));
        assertThatThrownBy(() -> rebuild.start(IndexType.TUTORS))
                .isInstanceOfSatisfying(
                        SearchFailure.class, e -> assertThat(e.code()).isEqualTo("REPUTATION_EXPORT_VERSION_REQUIRED"));
        assertThatThrownBy(() -> rebuild.start(IndexType.OPPORTUNITIES))
                .isInstanceOfSatisfying(SearchFailure.class, e -> assertThat(e.code())
                        .isEqualTo("OPPORTUNITY_EXPORT_VERSION_REQUIRED"));
        verifyNoInteractions(index, jobs, snapshots);
    }
}
