package com.tutornet.skill.adapter.out.persistence.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        name = "tutor_skills",
        uniqueConstraints = {@UniqueConstraint(columnNames = {"tutor_user_id", "skill_id"})})
@Getter
@Setter
@NoArgsConstructor
public class TutorSkillJpaEntity {

    @Id
    private UUID id;

    @Column(name = "tutor_user_id", nullable = false)
    private UUID tutorUserId;

    @Column(name = "skill_id", nullable = false)
    private UUID skillId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public TutorSkillJpaEntity(UUID id, UUID tutorUserId, UUID skillId, Instant createdAt, Instant updatedAt) {
        this.id = id;
        this.tutorUserId = tutorUserId;
        this.skillId = skillId;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }
}
