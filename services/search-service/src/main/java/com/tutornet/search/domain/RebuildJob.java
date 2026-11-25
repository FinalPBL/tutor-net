package com.tutornet.search.domain;

import java.time.Instant;
import java.util.UUID;

public record RebuildJob(
        UUID id,
        IndexType indexType,
        String sourceIndex,
        String targetIndex,
        Status status,
        long processedDocuments,
        long failedDocuments,
        Instant startedAt,
        Instant completedAt,
        String errorMessage,
        Instant createdAt,
        Instant updatedAt) {
    public enum Status {
        QUEUED,
        RUNNING,
        VERIFYING,
        SWITCHING,
        SUCCEEDED,
        FAILED
    }
}
