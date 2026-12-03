package com.tutornet.search.application.usecase;

import com.tutornet.search.application.port.in.ProjectionOperations;
import com.tutornet.search.application.port.out.*;
import com.tutornet.search.domain.*;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

public class ProjectionUseCase implements ProjectionOperations {
    private final SearchIndex index;
    private final RebuildStore jobs;
    private final ProjectionSnapshots snapshots;
    /** Sources fed by owner-native events instead of versioned search.*.v1 snapshots. */
    private final Set<ProjectionSource> ownerSources;

    public ProjectionUseCase(
            SearchIndex index, RebuildStore jobs, ProjectionSnapshots snapshots, Set<ProjectionSource> ownerSources) {
        this.index = index;
        this.jobs = jobs;
        this.snapshots = snapshots;
        this.ownerSources = ownerSources.isEmpty() ? Set.of() : Set.copyOf(EnumSet.copyOf(ownerSources));
    }

    @Override
    public void apply(ProjectionChange change) {
        if (ownerSources.contains(change.source()))
            throw new IllegalArgumentException(
                    "Versioned " + change.source() + " events cannot mix with owner-native events");
        var type = change.source().indexType();
        RuntimeException failed = jobs.locked(type, () -> {
            var active = jobs.activeJobs(type);
            try {
                index.apply(type.alias(), change);
                for (var job : active) index.apply(job.targetIndex(), change);
                return null;
            } catch (RuntimeException failure) {
                for (var job : active) {
                    // A committed alias swap must be reconciled, never reported FAILED.
                    if (job.status() == RebuildJob.Status.SWITCHING) {
                        try {
                            if (job.targetIndex().equals(index.current(type))) continue;
                        } catch (RuntimeException unavailable) {
                            continue;
                        }
                    }
                    jobs.transition(
                            job.id(),
                            RebuildJob.Status.FAILED,
                            job.processedDocuments(),
                            job.failedDocuments() + 1,
                            "LIVE_PROJECTION_WRITE_FAILED");
                }
                // Commit the failed target before releasing the writer/cutover lock.
                return failure;
            }
        });
        if (failed != null) throw failed; // Kafka retries; metadata must not roll back with this exception.
    }

    @Override
    public void refreshProfile(UUID userId) {
        require(ProjectionSource.PROFILE);
        ownerWrite(IndexType.TUTORS, () -> {
            var profile = snapshots.profile(userId);
            index.replaceLegacyProfile(IndexType.TUTORS.alias(), userId, profile);
        });
    }

    @Override
    public void refreshSkills(UUID userId) {
        require(ProjectionSource.SKILLS);
        ownerWrite(IndexType.TUTORS, () -> {
            var skills = snapshots.skills(userId);
            index.replaceLegacySkills(IndexType.TUTORS.alias(), userId, skills);
        });
    }

    @Override
    public void replaceReputation(UUID tutorUserId, Instant occurredAt, ProjectionData.Reputation reputation) {
        require(ProjectionSource.REPUTATION);
        long revision = revision(occurredAt);
        ownerWrite(
                IndexType.TUTORS,
                () -> index.replaceOrdered(
                        IndexType.TUTORS.alias(), tutorUserId, ProjectionSource.REPUTATION, revision, reputation));
    }

    @Override
    public void replaceOpportunity(UUID opportunityId, Instant occurredAt, ProjectionData.Opportunity opportunity) {
        require(ProjectionSource.OPPORTUNITY);
        long revision = revision(occurredAt);
        ownerWrite(
                IndexType.OPPORTUNITIES,
                () -> index.replaceOrdered(
                        IndexType.OPPORTUNITIES.alias(),
                        opportunityId,
                        ProjectionSource.OPPORTUNITY,
                        revision,
                        opportunity));
    }

    /** Owner events carry no source revision; their envelope time in microseconds orders them instead. */
    private static long revision(Instant occurredAt) {
        if (occurredAt == null) throw new IllegalArgumentException("occurredAt required");
        return ChronoUnit.MICROS.between(Instant.EPOCH, occurredAt);
    }

    /**
     * Owner-native writes go only to the read alias, so no rebuild of the same index may complete afterwards: its
     * target would miss them and the alias swap would silently drop them. Fail such rebuilds before writing.
     */
    private void ownerWrite(IndexType type, Runnable write) {
        jobs.locked(type, () -> {
            for (var job : jobs.activeJobs(type)) {
                // An alias swap that already committed points the alias at the target, so the write reaches it.
                if (job.status() == RebuildJob.Status.SWITCHING
                        && job.targetIndex().equals(index.current(type))) continue;
                jobs.transition(
                        job.id(),
                        RebuildJob.Status.FAILED,
                        job.processedDocuments(),
                        job.failedDocuments(),
                        "OWNER_NATIVE_SOURCE_ENABLED");
            }
            write.run();
            return null;
        });
    }

    private void require(ProjectionSource source) {
        if (!ownerSources.contains(source))
            throw new IllegalArgumentException("Owner-native " + source + " events are disabled");
    }
}
