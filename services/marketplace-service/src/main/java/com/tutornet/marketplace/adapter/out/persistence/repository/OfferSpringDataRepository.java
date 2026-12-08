package com.tutornet.marketplace.adapter.out.persistence.repository;

import com.tutornet.marketplace.adapter.out.persistence.entity.OfferJpaEntity;
import com.tutornet.marketplace.domain.TutorOffer.Status;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OfferSpringDataRepository extends JpaRepository<OfferJpaEntity, UUID> {

    @Query("select o.opportunityId from OfferJpaEntity o where o.id = :id")
    Optional<UUID> findOpportunityIdOf(@Param("id") UUID offerId);

    List<OfferJpaEntity> findByOpportunityIdOrderByCreatedAtAsc(UUID opportunityId);

    List<OfferJpaEntity> findByOpportunityIdOrderByCreatedAtAscIdAsc(UUID opportunityId, Pageable page);

    List<OfferJpaEntity> findByTutorUserIdOrderByCreatedAtDescIdDesc(UUID tutorUserId, Pageable page);

    boolean existsByOpportunityIdAndTutorUserId(UUID opportunityId, UUID tutorUserId);

    @Query("""
            select count(o) > 0 from OfferJpaEntity o, OpportunityJpaEntity p
            where p.id = o.opportunityId and o.status in :statuses
              and ((o.tutorUserId = :a and p.learnerUserId = :b) or (o.tutorUserId = :b and p.learnerUserId = :a))
            """)
    boolean existsOfferBetween(
            @Param("a") UUID userA, @Param("b") UUID userB, @Param("statuses") Collection<Status> statuses);
}
