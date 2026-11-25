package com.tutornet.skill.application.port.in;

import com.tutornet.skill.domain.Skill;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public interface SkillServicePort {

    Skill createSkill(String name, String description, Set<UUID> subjectIds);

    Skill updateSkill(UUID id, String name, String description, Set<UUID> subjectIds, Boolean active);

    Skill getSkillById(UUID id);

    List<Skill> getSkillsBySubject(UUID subjectId, boolean activeOnly);

    List<Skill> getSkills(boolean activeOnly);

    Skill linkSubject(UUID skillId, UUID subjectId);

    Skill unlinkSubject(UUID skillId, UUID subjectId);
}
