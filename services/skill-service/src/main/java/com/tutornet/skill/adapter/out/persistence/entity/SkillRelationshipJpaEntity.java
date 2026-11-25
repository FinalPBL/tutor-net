package com.tutornet.skill.adapter.out.persistence.entity;

import com.tutornet.skill.domain.SkillRelationshipType;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "skill_relationships")
@Getter
@NoArgsConstructor
public class SkillRelationshipJpaEntity {
    @Id
    private UUID id;

    @Column(name = "source_skill_id", nullable = false)
    private UUID sourceSkillId;

    @Column(name = "target_skill_id", nullable = false)
    private UUID targetSkillId;

    @Enumerated(EnumType.STRING)
    @Column(name = "relationship_type", nullable = false, length = 32)
    private SkillRelationshipType relationshipType;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    public SkillRelationshipJpaEntity(
            UUID id,
            UUID sourceSkillId,
            UUID targetSkillId,
            SkillRelationshipType relationshipType,
            Instant createdAt) {
        this.id = id;
        this.sourceSkillId = sourceSkillId;
        this.targetSkillId = targetSkillId;
        this.relationshipType = relationshipType;
        this.createdAt = createdAt;
    }
}
