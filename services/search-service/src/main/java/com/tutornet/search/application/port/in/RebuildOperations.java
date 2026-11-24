package com.tutornet.search.application.port.in;

import com.tutornet.search.domain.IndexType;
import com.tutornet.search.domain.RebuildJob;
import java.util.List;
import java.util.UUID;

public interface RebuildOperations {
    RebuildJob start(IndexType type);

    RebuildJob get(UUID id);

    List<RebuildJob> list(IndexType type, RebuildJob.Status status, int page, int size);

    void runPending();
}
