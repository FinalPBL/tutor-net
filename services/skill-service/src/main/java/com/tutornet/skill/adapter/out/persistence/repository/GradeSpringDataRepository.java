package com.tutornet.skill.adapter.out.persistence.repository;

import com.tutornet.skill.adapter.out.persistence.entity.GradeJpaEntity;
import com.tutornet.skill.domain.EntityStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface GradeSpringDataRepository extends JpaRepository<GradeJpaEntity, UUID> {

    Optional<GradeJpaEntity> findByCode(String code);

    List<GradeJpaEntity> findByStatus(EntityStatus status);

    boolean existsByCode(String code);
}
