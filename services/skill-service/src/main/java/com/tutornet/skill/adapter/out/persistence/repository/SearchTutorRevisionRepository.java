package com.tutornet.skill.adapter.out.persistence.repository;

import com.tutornet.skill.adapter.out.persistence.entity.SearchTutorRevisionEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;

public interface SearchTutorRevisionRepository extends JpaRepository<SearchTutorRevisionEntity, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<SearchTutorRevisionEntity> findForUpdateByTutorUserId(UUID tutorUserId);
}
