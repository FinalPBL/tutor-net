package com.tutornet.search.application.usecase;

import com.tutornet.search.application.port.in.ProjectionOperations;
import com.tutornet.search.application.port.out.*;
import com.tutornet.search.domain.*;
import java.util.UUID;

public class ProjectionUseCase implements ProjectionOperations {
    private final SearchIndex index;
    private final RebuildStore jobs;
    private final ProjectionSnapshots snapshots;
    private final boolean legacyProfile;

    public ProjectionUseCase(
            SearchIndex index, RebuildStore jobs, ProjectionSnapshots snapshots, boolean legacyProfile) {
        this.index = index;
        this.jobs = jobs;
        this.snapshots = snapshots;
        this.legacyProfile = legacyProfile;
    }

    @Override
    public void apply(ProjectionChange change) {
        if (legacyProfile && change.source() == ProjectionSource.PROFILE)
            throw new IllegalArgumentException("Versioned Profile events cannot mix with legacy notifications");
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
        if (!legacyProfile) throw new IllegalArgumentException("Legacy Profile notifications are disabled");
        jobs.locked(IndexType.TUTORS, () -> {
            var profile = snapshots.profile(userId);
            index.replaceLegacyProfile(IndexType.TUTORS.alias(), userId, profile);
            return null;
        });
    }
}
