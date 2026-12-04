package com.tutornet.profile.adapter.out.persistence.repository;

import com.tutornet.profile.adapter.out.persistence.entity.SearchProfileExportItemEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SearchProfileExportItemRepository extends JpaRepository<SearchProfileExportItemEntity, UUID> {
    List<SearchProfileExportItemEntity> findTop500BySnapshotIdAndOrdinalGreaterThanOrderByOrdinalAsc(
            UUID snapshotId, int ordinal);
}
