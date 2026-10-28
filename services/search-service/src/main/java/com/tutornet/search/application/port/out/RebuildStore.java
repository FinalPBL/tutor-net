package com.tutornet.search.application.port.out;

import com.tutornet.search.domain.*;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;

public interface RebuildStore {
    <T> T locked(IndexType type, Supplier<T> work);

    RebuildJob enqueue(IndexType type, String source, String target, UUID id);

    Optional<RebuildJob> find(UUID id);

    List<RebuildJob> list(IndexType type, RebuildJob.Status status, int page, int size);

    List<RebuildJob> activeJobs(IndexType type);

    void transition(UUID id, RebuildJob.Status status, long processed, long failed, String error);

    void runOne(IndexType type, Consumer<RebuildJob> worker);
}
