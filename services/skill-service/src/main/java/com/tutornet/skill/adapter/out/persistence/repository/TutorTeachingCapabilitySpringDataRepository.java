package com.tutornet.skill.adapter.out.persistence.repository;

import com.tutornet.skill.adapter.out.persistence.entity.TutorTeachingCapabilityJpaEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface TutorTeachingCapabilitySpringDataRepository
        extends JpaRepository<TutorTeachingCapabilityJpaEntity, UUID> {

    List<TutorTeachingCapabilityJpaEntity> findByTutorUserId(UUID tutorUserId);

    List<TutorTeachingCapabilityJpaEntity> findBySubjectId(UUID subjectId);

    List<TutorTeachingCapabilityJpaEntity> findByGradeId(UUID gradeId);

    void deleteByTutorUserId(UUID tutorUserId);
}
