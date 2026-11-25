package com.tutornet.skill.adapter.out.persistence.entity;

import com.tutornet.skill.domain.EntityStatus;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "skills")
@Getter
@Setter
@NoArgsConstructor
public class SkillJpaEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private EntityStatus status;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "subject_skills", joinColumns = @JoinColumn(name = "skill_id"))
    @Column(name = "subject_id", nullable = false)
    private Set<UUID> subjectIds = new HashSet<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public SkillJpaEntity(
            UUID id,
            String name,
            String description,
            EntityStatus status,
            Set<UUID> subjectIds,
            Instant createdAt,
            Instant updatedAt) {
        this.id = id;
        this.name = name;
        this.description = description;
        this.status = status;
        this.subjectIds = subjectIds != null ? new HashSet<>(subjectIds) : new HashSet<>();
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }
}
