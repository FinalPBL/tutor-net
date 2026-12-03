package com.tutornet.search.application.usecase;

import com.tutornet.search.application.SearchFailure;
import com.tutornet.search.application.port.in.RebuildOperations;
import com.tutornet.search.application.port.out.*;
import com.tutornet.search.domain.*;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

public class RebuildUseCase implements RebuildOperations {
    private final RebuildStore jobs;
    private final SearchIndex index;
    private final ProjectionSnapshots snapshots;
    private final Supplier<UUID> ids;
    /** Owner-native sources have no versioned export, so a full rebuild cannot be trusted. */
    private final Set<ProjectionSource> ownerSources;

    public RebuildUseCase(
            RebuildStore jobs,
            SearchIndex index,
            ProjectionSnapshots snapshots,
            Supplier<UUID> ids,
            Set<ProjectionSource> ownerSources) {
        this.jobs = jobs;
        this.index = index;
        this.snapshots = snapshots;
        this.ids = ids;
        this.ownerSources = Set.copyOf(ownerSources);
    }

    @Override
    public RebuildJob start(IndexType type) {
        if (type == null) throw new IllegalArgumentException("indexType required");
        String blocked = ownerBlock(type);
        if (blocked != null) throw SearchFailure.unavailable(blocked);
        snapshots.requireExport(type);
        return jobs.locked(type, () -> {
            index.initialize(type);
            UUID id = ids.get();
            return jobs.enqueue(type, index.current(type), type.prefix() + "-v1-" + id, id);
        });
    }

    @Override
    public RebuildJob get(UUID id) {
        return jobs.find(id).orElseThrow(() -> new SearchFailure(404, "REBUILD_NOT_FOUND", "Rebuild not found"));
    }

    @Override
    public List<RebuildJob> list(IndexType type, RebuildJob.Status status, int page, int size) {
        if (page < 0 || page > 10_000 || size < 1 || size > 100)
            throw new IllegalArgumentException("Invalid page/size");
        return jobs.list(type, status, page, size);
    }

    @Override
    public void runPending() {
        for (var type : IndexType.values()) jobs.runOne(type, this::run);
    }

    /** Owner-native sources have no versioned export; returns the refusal code, or null when a rebuild is allowed. */
    private String ownerBlock(IndexType type) {
        for (var source : ProjectionSource.forIndex(type))
            if (ownerSources.contains(source))
                return (source == ProjectionSource.SKILLS ? "SKILL" : source.name()) + "_EXPORT_VERSION_REQUIRED";
        return null;
    }

    private void run(RebuildJob job) {
        if (job.status() != RebuildJob.Status.QUEUED) {
            recover(job);
            return;
        }
        // Queued before owner-native mode was enabled: completing it would swap in an index without owner writes.
        String blocked = ownerBlock(job.indexType());
        if (blocked != null) {
            jobs.locked(job.indexType(), () -> {
                if (get(job.id()).status() == RebuildJob.Status.QUEUED)
                    jobs.transition(job.id(), RebuildJob.Status.FAILED, 0, 0, blocked);
                return null;
            });
            return;
        }
        try {
            jobs.locked(job.indexType(), () -> {
                index.create(job.indexType(), job.targetIndex());
                jobs.transition(job.id(), RebuildJob.Status.RUNNING, 0, 0, null);
                return null;
            });
            for (var source : ProjectionSource.forIndex(job.indexType())) backfill(job, source);
            jobs.locked(job.indexType(), () -> {
                assertRunning(job);
                long count = index.refreshAndCount(job.targetIndex());
                jobs.transition(job.id(), RebuildJob.Status.VERIFYING, count, 0, null);
                if (!job.sourceIndex().equals(index.current(job.indexType())))
                    throw SearchFailure.unavailable("ALIAS_CHANGED");
                jobs.transition(job.id(), RebuildJob.Status.SWITCHING, count, 0, null);
                return null;
            });
            // Persist SWITCHING before the external effect, for crash reconciliation.
            jobs.locked(job.indexType(), () -> {
                if (get(job.id()).status() != RebuildJob.Status.SWITCHING)
                    throw SearchFailure.unavailable("REBUILD_OWNERSHIP_LOST");
                // Writers use this lock too: refresh includes all acknowledged dual-writes.
                long count = index.refreshAndCount(job.targetIndex());
                index.switchAlias(job.indexType(), job.sourceIndex(), job.targetIndex());
                jobs.transition(job.id(), RebuildJob.Status.SUCCEEDED, count, 0, null);
                return null;
            });
        } catch (RuntimeException failure) {
            var latest = get(job.id());
            if (latest.status() == RebuildJob.Status.SWITCHING) recover(latest);
            else
                jobs.locked(job.indexType(), () -> {
                    var current = get(job.id());
                    if (current.status() != RebuildJob.Status.SUCCEEDED && current.status() != RebuildJob.Status.FAILED)
                        jobs.transition(
                                job.id(),
                                RebuildJob.Status.FAILED,
                                current.processedDocuments(),
                                current.failedDocuments() + (failure instanceof DocumentWriteFailure ? 1 : 0),
                                failure instanceof SearchFailure e
                                        ? e.code()
                                        : failure instanceof DocumentWriteFailure
                                                ? "REBUILD_DOCUMENT_WRITE_FAILED"
                                                : "REBUILD_FAILED");
                    return null;
                });
        }
    }

    private void backfill(RebuildJob job, ProjectionSource source) {
        String snapshotId = null, cursor = null;
        var seen = new HashSet<String>();
        int pages = 0;
        do {
            if (++pages > 100_000) throw SearchFailure.unavailable("EXPORT_PAGE_LIMIT");
            var page = snapshots.page(source, snapshotId, cursor);
            if (page.snapshotId() == null
                    || page.snapshotId().isBlank()
                    || (snapshotId != null && !snapshotId.equals(page.snapshotId())))
                throw SearchFailure.unavailable("EXPORT_SNAPSHOT_CHANGED");
            snapshotId = page.snapshotId();
            for (var item : page.items()) {
                if (item.source() != source) throw SearchFailure.unavailable("EXPORT_SOURCE_MISMATCH");
                try {
                    jobs.locked(job.indexType(), () -> {
                        assertRunning(job);
                        index.apply(job.targetIndex(), item);
                        return null;
                    });
                } catch (RuntimeException failure) {
                    throw new DocumentWriteFailure(failure);
                }
            }
            jobs.locked(job.indexType(), () -> {
                assertRunning(job);
                jobs.transition(job.id(), RebuildJob.Status.RUNNING, index.refreshAndCount(job.targetIndex()), 0, null);
                return null;
            });
            cursor = page.nextCursor();
            if (cursor != null && (cursor.isBlank() || !seen.add(cursor)))
                throw SearchFailure.unavailable("EXPORT_CURSOR_LOOP");
        } while (cursor != null);
    }

    private void assertRunning(RebuildJob job) {
        if (get(job.id()).status() != RebuildJob.Status.RUNNING)
            throw SearchFailure.unavailable("REBUILD_OWNERSHIP_LOST");
    }

    private static final class DocumentWriteFailure extends RuntimeException {
        DocumentWriteFailure(RuntimeException cause) {
            super(cause);
        }
    }

    private void recover(RebuildJob job) {
        jobs.locked(job.indexType(), () -> {
            var current = get(job.id());
            if (current.status() == RebuildJob.Status.SUCCEEDED || current.status() == RebuildJob.Status.FAILED)
                return null;
            String alias = index.current(job.indexType()); // If unavailable, leave pending for a later reconciliation.
            if (job.targetIndex().equals(alias))
                jobs.transition(
                        job.id(), RebuildJob.Status.SUCCEEDED, index.refreshAndCount(job.targetIndex()), 0, null);
            else
                jobs.transition(
                        job.id(),
                        RebuildJob.Status.FAILED,
                        current.processedDocuments(),
                        current.failedDocuments(),
                        "INTERRUPTED_REBUILD_RESTART_REQUIRED");
            return null;
        });
    }
}
