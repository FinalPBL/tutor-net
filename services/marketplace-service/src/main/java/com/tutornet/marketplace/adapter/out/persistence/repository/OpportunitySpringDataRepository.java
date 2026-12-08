package com.tutornet.marketplace.adapter.out.persistence.repository;

import com.tutornet.marketplace.adapter.out.persistence.entity.OpportunityJpaEntity;
import com.tutornet.marketplace.domain.TutoringOpportunity.Status;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OpportunitySpringDataRepository extends JpaRepository<OpportunityJpaEntity, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from OpportunityJpaEntity o where o.id = :id")
    Optional<OpportunityJpaEntity> findByIdForUpdate(@Param("id") UUID id);

    List<OpportunityJpaEntity> findByStatusOrderByCreatedAtDescIdDesc(Status status, Pageable page);

    List<OpportunityJpaEntity> findByLearnerUserIdOrderByCreatedAtDescIdDesc(UUID learnerUserId, Pageable page);
}
