package com.tutornet.skill.application.port.out;

import com.tutornet.skill.domain.SkillRelationship;
import java.util.List;
import java.util.UUID;

public interface SkillRelationshipRepositoryPort {
    SkillRelationship save(SkillRelationship relationship);

    List<SkillRelationship> findBySkillId(UUID skillId);

    List<SkillRelationship> findHierarchical();

    boolean exists(UUID sourceSkillId, UUID targetSkillId, String relationshipType);
}
