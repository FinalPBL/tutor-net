package com.tutornet.marketplace.adapter.out.persistence.repository;

import com.tutornet.marketplace.adapter.out.persistence.entity.RelationshipJpaEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RelationshipSpringDataRepository extends JpaRepository<RelationshipJpaEntity, UUID> {

    List<RelationshipJpaEntity> findByLearnerUserIdOrTutorUserIdOrderByCreatedAtDescIdDesc(
            UUID learner, UUID tutor, Pageable page);

    @Query("""
            select count(r) > 0 from RelationshipJpaEntity r
            where (r.learnerUserId = :a and r.tutorUserId = :b) or (r.learnerUserId = :b and r.tutorUserId = :a)
            """)
    boolean existsBetween(@Param("a") UUID userA, @Param("b") UUID userB);
}
