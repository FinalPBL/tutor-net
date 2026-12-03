package com.tutornet.skill.application.port.out;

import com.tutornet.skill.domain.Skill;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Outbound port for Skill persistence.
 */
public interface SkillRepositoryPort {

    Skill save(Skill skill);

    Optional<Skill> findById(UUID id);

    List<Skill> findBySubjectId(UUID subjectId, boolean activeOnly);

    List<Skill> findAll(boolean activeOnly);

    boolean existsById(UUID id);
}
