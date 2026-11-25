package com.tutornet.skill.application.port.in;

import com.tutornet.skill.domain.SkillRelationship;
import com.tutornet.skill.domain.SkillRelationshipType;
import java.util.List;
import java.util.UUID;

public interface SkillRelationshipServicePort {
    SkillRelationship create(UUID sourceSkillId, UUID targetSkillId, SkillRelationshipType type);

    List<SkillRelationship> findForSkill(UUID skillId);
}
