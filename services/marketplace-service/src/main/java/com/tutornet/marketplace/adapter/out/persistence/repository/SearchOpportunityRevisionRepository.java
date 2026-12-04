package com.tutornet.marketplace.adapter.out.persistence.repository;

import com.tutornet.marketplace.adapter.out.persistence.entity.SearchOpportunityRevisionJpaEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;

public interface SearchOpportunityRevisionRepository extends JpaRepository<SearchOpportunityRevisionJpaEntity, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<SearchOpportunityRevisionJpaEntity> findForUpdateByOpportunityId(UUID opportunityId);
}
