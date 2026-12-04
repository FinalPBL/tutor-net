package com.tutornet.profile.adapter.out.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "profile_search_export_item")
public class SearchProfileExportItemEntity {
    @Id
    private UUID id;

    @Column(nullable = false)
    private UUID snapshotId;

    @Column(nullable = false)
    private int ordinal;

    @Column(nullable = false)
    private UUID userId;

    @Column(nullable = false)
    private long revision;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String snapshotJson;

    protected SearchProfileExportItemEntity() {}

    public SearchProfileExportItemEntity(
            UUID id, UUID snapshotId, int ordinal, UUID userId, long revision, String snapshotJson) {
        this.id = id;
        this.snapshotId = snapshotId;
        this.ordinal = ordinal;
        this.userId = userId;
        this.revision = revision;
        this.snapshotJson = snapshotJson;
    }

    public int ordinal() {
        return ordinal;
    }

    public UUID userId() {
        return userId;
    }

    public long revision() {
        return revision;
    }

    public String snapshotJson() {
        return snapshotJson;
    }
}
