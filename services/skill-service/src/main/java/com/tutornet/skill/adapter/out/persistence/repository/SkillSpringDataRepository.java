package com.tutornet.skill.adapter.out.persistence.repository;

import com.tutornet.skill.adapter.out.persistence.entity.SkillJpaEntity;
import com.tutornet.skill.domain.EntityStatus;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SkillSpringDataRepository extends JpaRepository<SkillJpaEntity, UUID> {

    List<SkillJpaEntity> findByStatus(EntityStatus status, Pageable pageable);

    @Query("SELECT s FROM SkillJpaEntity s JOIN s.subjectIds sub WHERE sub = :subjectId")
    List<SkillJpaEntity> findBySubjectId(@Param("subjectId") UUID subjectId, Pageable pageable);

    @Query("SELECT s FROM SkillJpaEntity s JOIN s.subjectIds sub WHERE sub = :subjectId AND s.status = :status")
    List<SkillJpaEntity> findBySubjectIdAndStatus(
            @Param("subjectId") UUID subjectId, @Param("status") EntityStatus status, Pageable pageable);
}
