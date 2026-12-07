package com.tutornet.skill.adapter.out.persistence.repository;

import com.tutornet.skill.adapter.out.persistence.entity.SkillRelationshipJpaEntity;
import com.tutornet.skill.domain.SkillRelationshipType;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Pageable;

public interface SkillRelationshipSpringDataRepository extends JpaRepository<SkillRelationshipJpaEntity, UUID> {
    List<SkillRelationshipJpaEntity> findBySourceSkillIdOrTargetSkillId(
            UUID sourceSkillId, UUID targetSkillId, Pageable pageable);

    List<SkillRelationshipJpaEntity> findByRelationshipTypeIn(Collection<SkillRelationshipType> types);

    boolean existsBySourceSkillIdAndTargetSkillIdAndRelationshipType(
            UUID sourceSkillId, UUID targetSkillId, SkillRelationshipType relationshipType);
}
