package com.tutornet.skill.adapter.out.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "skill_search_tutor_revision")
public class SearchTutorRevisionEntity {
    @Id private UUID tutorUserId;
    @Column(nullable = false) private long revision;

    protected SearchTutorRevisionEntity() {}

    public SearchTutorRevisionEntity(UUID tutorUserId) {
        this.tutorUserId = tutorUserId;
    }

    public long nextRevision() { return ++revision; }
}
