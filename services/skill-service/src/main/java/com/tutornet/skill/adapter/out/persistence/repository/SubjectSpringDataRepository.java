package com.tutornet.skill.adapter.out.persistence.repository;

import com.tutornet.skill.adapter.out.persistence.entity.SubjectJpaEntity;
import com.tutornet.skill.domain.EntityStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SubjectSpringDataRepository extends JpaRepository<SubjectJpaEntity, UUID> {

    Optional<SubjectJpaEntity> findByCode(String code);

    List<SubjectJpaEntity> findByStatus(EntityStatus status, Pageable pageable);

    List<SubjectJpaEntity> findByStatus(EntityStatus status);

    boolean existsByCode(String code);
}
