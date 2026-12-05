package com.tutornet.profile.adapter.out.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "profile_search_profile_revision")
public class SearchProfileRevisionEntity {
    @Id
    private UUID userId;

    @Column(nullable = false)
    private long revision;

    protected SearchProfileRevisionEntity() {}

    public SearchProfileRevisionEntity(UUID userId) {
        this.userId = userId;
    }

    public long nextRevision() {
        return ++revision;
    }

    public long currentRevision() {
        return revision;
    }
}
