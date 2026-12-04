package com.tutornet.profile.adapter.out.persistence.repository;

import com.tutornet.profile.adapter.out.persistence.entity.SearchProfileRevisionEntity;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface SearchProfileRevisionRepository extends JpaRepository<SearchProfileRevisionEntity, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<SearchProfileRevisionEntity> findForUpdateByUserId(UUID userId);
}
