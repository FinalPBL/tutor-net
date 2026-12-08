package com.tutornet.skill.application.port.out;

import com.tutornet.skill.domain.SkillRelationship;
import java.util.List;
import java.util.UUID;

public interface SkillRelationshipRepositoryPort {
    SkillRelationship save(SkillRelationship relationship);

    default List<SkillRelationship> findBySkillId(UUID skillId) {
        return findBySkillId(skillId, 0, 20);
    }

    List<SkillRelationship> findBySkillId(UUID skillId, int page, int size);

    List<SkillRelationship> findHierarchical();

    boolean exists(UUID sourceSkillId, UUID targetSkillId, String relationshipType);
}
