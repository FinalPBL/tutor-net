package com.tutornet.search.application.usecase;

import com.tutornet.search.application.port.in.ProjectionOperations;
import com.tutornet.search.application.port.out.*;
import com.tutornet.search.domain.*;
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
        jobs.locked(IndexType.TUTORS, () -> {
            var profile = snapshots.profile(userId);
            index.replaceLegacyProfile(IndexType.TUTORS.alias(), userId, profile);
            return null;
        });
    }

    @Override
    public void refreshSkills(UUID userId) {
        require(ProjectionSource.SKILLS);
        jobs.locked(IndexType.TUTORS, () -> {
            var skills = snapshots.skills(userId);
            index.replaceLegacySkills(IndexType.TUTORS.alias(), userId, skills);
            return null;
        });
    }

    @Override
    public void replaceReputation(UUID tutorUserId, ProjectionData.Reputation reputation) {
        require(ProjectionSource.REPUTATION);
        jobs.locked(IndexType.TUTORS, () -> {
            index.replaceLegacy(IndexType.TUTORS.alias(), tutorUserId, ProjectionSource.REPUTATION, reputation);
            return null;
        });
    }

    @Override
    public void replaceOpportunity(UUID opportunityId, ProjectionData.Opportunity opportunity) {
        require(ProjectionSource.OPPORTUNITY);
        jobs.locked(IndexType.OPPORTUNITIES, () -> {
            index.replaceLegacy(
                    IndexType.OPPORTUNITIES.alias(), opportunityId, ProjectionSource.OPPORTUNITY, opportunity);
            return null;
        });
    }

    private void require(ProjectionSource source) {
        if (!ownerSources.contains(source))
            throw new IllegalArgumentException("Owner-native " + source + " events are disabled");
    }
}
