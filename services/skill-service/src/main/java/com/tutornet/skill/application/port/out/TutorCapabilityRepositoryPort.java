package com.tutornet.skill.application.port.out;

import com.tutornet.skill.domain.TutorCapability;
import java.util.Optional;
import java.util.List;
import java.util.UUID;

/**
 * Outbound port for TutorCapability aggregate persistence.
 */
public interface TutorCapabilityRepositoryPort {

    TutorCapability save(TutorCapability capability);

    Optional<TutorCapability> findByTutorUserId(UUID tutorUserId);

    List<TutorCapability> findBySubjectId(UUID subjectId);

    List<TutorCapability> findByGradeId(UUID gradeId);

    List<TutorCapability> findBySkillId(UUID skillId);
}
