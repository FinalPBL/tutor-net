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

    default List<Skill> findBySubjectId(UUID subjectId, boolean activeOnly) {
        return findBySubjectId(subjectId, activeOnly, 0, 20);
    }

    List<Skill> findBySubjectId(UUID subjectId, boolean activeOnly, int page, int size);

    default List<Skill> findAll(boolean activeOnly) {
        return findAll(activeOnly, 0, 20);
    }

    List<Skill> findAll(boolean activeOnly, int page, int size);

    boolean existsById(UUID id);
}
