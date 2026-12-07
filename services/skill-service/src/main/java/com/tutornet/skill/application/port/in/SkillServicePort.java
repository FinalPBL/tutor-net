package com.tutornet.skill.application.port.in;

import com.tutornet.skill.domain.Skill;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface SkillServicePort {

    Skill createSkill(String name, String description, Set<UUID> subjectIds);

    Skill updateSkill(UUID id, String name, String description, Set<UUID> subjectIds, Boolean active);

    Skill getSkillById(UUID id);

    default List<Skill> getSkillsBySubject(UUID subjectId, boolean activeOnly) {
        return getSkillsBySubject(subjectId, activeOnly, 0, 20);
    }

    List<Skill> getSkillsBySubject(UUID subjectId, boolean activeOnly, int page, int size);

    default List<Skill> getSkills(boolean activeOnly) {
        return getSkills(activeOnly, 0, 20);
    }

    List<Skill> getSkills(boolean activeOnly, int page, int size);

    Skill linkSubject(UUID skillId, UUID subjectId);

    Skill unlinkSubject(UUID skillId, UUID subjectId);
}
