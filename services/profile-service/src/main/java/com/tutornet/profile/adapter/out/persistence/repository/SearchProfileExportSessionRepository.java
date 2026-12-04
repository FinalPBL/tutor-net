package com.tutornet.profile.adapter.out.persistence.repository;

import com.tutornet.profile.adapter.out.persistence.entity.SearchProfileExportSessionEntity;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SearchProfileExportSessionRepository
        extends JpaRepository<SearchProfileExportSessionEntity, UUID> {}
