package com.tutornet.profile.adapter.out.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "profile_search_export_session")
public class SearchProfileExportSessionEntity {
    @Id
    private UUID snapshotId;

    @Column(nullable = false)
    private Instant expiresAt;

    protected SearchProfileExportSessionEntity() {}

    public SearchProfileExportSessionEntity(UUID snapshotId, Instant expiresAt) {
        this.snapshotId = snapshotId;
        this.expiresAt = expiresAt;
    }

    public UUID snapshotId() {
        return snapshotId;
    }

    public Instant expiresAt() {
        return expiresAt;
    }
}
