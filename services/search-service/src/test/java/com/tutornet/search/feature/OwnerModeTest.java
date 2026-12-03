package com.tutornet.search.feature;

import static com.tutornet.search.support.SearchFixtures.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.tutornet.search.application.SearchFailure;
import com.tutornet.search.application.port.out.*;
import com.tutornet.search.application.usecase.*;
import com.tutornet.search.domain.*;
import java.time.Instant;
import java.util.List;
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
        assertThatThrownBy(() -> disabled.replaceReputation(TUTOR, java.time.Instant.EPOCH, reputation))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> disabled.replaceOpportunity(TUTOR, java.time.Instant.EPOCH, withdrawn))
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

    @Test
    void ownerEventsCarryTheirTimeAsRevisionSoReplaysCannotWinOverNewerState() {
        lockRunsWork();
        var operations = new ProjectionUseCase(
                index, jobs, snapshots, Set.of(ProjectionSource.REPUTATION, ProjectionSource.OPPORTUNITY));
        var occurred = Instant.parse("2026-12-02T08:00:00.123456Z");
        var reputation = new ProjectionData.Reputation(null, 0);
        var closed = new ProjectionData.Opportunity("CLOSED", null, null, null, null, null, null, null, null, null);

        operations.replaceReputation(TUTOR, occurred, reputation);
        operations.replaceOpportunity(SECOND, occurred, closed);

        long micros = 1_796_198_400_123_456L;
        verify(index).replaceOrdered("tutors-read", TUTOR, ProjectionSource.REPUTATION, micros, reputation);
        verify(index).replaceOrdered("opportunities-read", SECOND, ProjectionSource.OPPORTUNITY, micros, closed);
        verify(index, never()).replaceLegacy(any(), any(), any(), any());
    }

    @Test
    void ownerWritesFailRebuildsThatWouldSwapInAnIndexWithoutThem() {
        lockRunsWork();
        var running = job(RebuildJob.Status.RUNNING, "tutors-v1-running");
        var committed = job(RebuildJob.Status.SWITCHING, "tutors-v1-committed");
        when(jobs.activeJobs(IndexType.TUTORS)).thenReturn(List.of(running, committed));
        when(index.current(IndexType.TUTORS)).thenReturn("tutors-v1-committed");
        var operations = new ProjectionUseCase(index, jobs, snapshots, Set.of(ProjectionSource.REPUTATION));

        operations.replaceReputation(TUTOR, Instant.EPOCH, new ProjectionData.Reputation(null, 0));

        verify(jobs).transition(running.id(), RebuildJob.Status.FAILED, 0, 0, "OWNER_NATIVE_SOURCE_ENABLED");
        // The committed swap already points the alias at its target, so the write reaches it.
        verify(jobs, never()).transition(eq(committed.id()), any(), anyLong(), anyLong(), any());
    }

    @Test
    void rebuildQueuedBeforeOwnerModeFailsInsteadOfSwapping() {
        lockRunsWork();
        var queued = job(RebuildJob.Status.QUEUED, "opportunities-v1-queued");
        doAnswer(call -> {
                    call.<java.util.function.Consumer<RebuildJob>>getArgument(1).accept(queued);
                    return null;
                })
                .when(jobs)
                .runOne(eq(IndexType.OPPORTUNITIES), any());
        when(jobs.find(queued.id())).thenReturn(java.util.Optional.of(queued));
        var rebuild =
                new RebuildUseCase(jobs, index, snapshots, UUID::randomUUID, Set.of(ProjectionSource.OPPORTUNITY));

        rebuild.runPending();

        verify(jobs).transition(queued.id(), RebuildJob.Status.FAILED, 0, 0, "OPPORTUNITY_EXPORT_VERSION_REQUIRED");
        verify(index, never()).create(any(), any());
        verify(index, never()).switchAlias(any(), any(), any());
    }

    @SuppressWarnings("unchecked")
    private void lockRunsWork() {
        when(jobs.locked(any(), any())).thenAnswer(call -> call.<java.util.function.Supplier<Object>>getArgument(1)
                .get());
    }

    private static RebuildJob job(RebuildJob.Status status, String target) {
        var type = target.startsWith("tutors") ? IndexType.TUTORS : IndexType.OPPORTUNITIES;
        return new RebuildJob(
                UUID.randomUUID(),
                type,
                type.prefix() + "-v1-source",
                target,
                status,
                0,
                0,
                null,
                null,
                null,
                Instant.EPOCH,
                Instant.EPOCH);
    }
}
