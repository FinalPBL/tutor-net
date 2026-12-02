package com.tutornet.search.application.port.out;

import com.tutornet.search.domain.*;
import java.util.List;
import java.util.UUID;

public interface ProjectionSnapshots {
    void requireExport(IndexType type);

    Page page(ProjectionSource source, String snapshotId, String cursor);

    ProjectionData.Profile profile(UUID userId);

    ProjectionData.Skills skills(UUID userId);

    record Page(String snapshotId, List<ProjectionChange> items, String nextCursor) {}
}
