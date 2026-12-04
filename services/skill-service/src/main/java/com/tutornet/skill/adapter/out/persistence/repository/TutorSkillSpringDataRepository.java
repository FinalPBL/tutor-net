package com.tutornet.skill.adapter.out.persistence.repository;

import com.tutornet.skill.adapter.out.persistence.entity.TutorSkillJpaEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface TutorSkillSpringDataRepository extends JpaRepository<TutorSkillJpaEntity, UUID> {

    List<TutorSkillJpaEntity> findByTutorUserId(UUID tutorUserId);

    List<TutorSkillJpaEntity> findBySkillId(UUID skillId);

    void deleteByTutorUserId(UUID tutorUserId);
}
