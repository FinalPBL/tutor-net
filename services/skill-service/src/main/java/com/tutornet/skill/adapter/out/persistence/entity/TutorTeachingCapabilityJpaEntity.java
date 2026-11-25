package com.tutornet.skill.adapter.out.persistence.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        name = "tutor_teaching_capabilities",
        uniqueConstraints = {@UniqueConstraint(columnNames = {"tutor_user_id", "subject_id", "grade_id"})})
@Getter
@Setter
@NoArgsConstructor
public class TutorTeachingCapabilityJpaEntity {

    @Id
    private UUID id;

    @Column(name = "tutor_user_id", nullable = false)
    private UUID tutorUserId;

    @Column(name = "subject_id", nullable = false)
    private UUID subjectId;

    @Column(name = "grade_id", nullable = false)
    private UUID gradeId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public TutorTeachingCapabilityJpaEntity(
            UUID id, UUID tutorUserId, UUID subjectId, UUID gradeId, Instant createdAt, Instant updatedAt) {
        this.id = id;
        this.tutorUserId = tutorUserId;
        this.subjectId = subjectId;
        this.gradeId = gradeId;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }
}
