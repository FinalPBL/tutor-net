package com.tutornet.search.application.port.out;

import com.tutornet.search.application.port.in.SearchOperations.Page;
import com.tutornet.search.application.port.in.SearchOperations.TutorSnapshot;
import com.tutornet.search.domain.*;
import java.util.UUID;

public interface SearchIndex {
    Page search(IndexType type, SearchCriteria criteria);

    TutorSnapshot tutorSnapshot(SearchCriteria criteria, UUID actor, String cursor);

    void create(IndexType type, String index);

    String current(IndexType type);

    void switchAlias(IndexType type, String expectedSource, String target);

    void apply(String target, ProjectionChange change);

    void replaceLegacyProfile(String target, UUID id, ProjectionData.Profile profile);

    void replaceLegacySkills(String target, UUID id, ProjectionData.Skills skills);

    void replaceLegacy(String target, UUID id, ProjectionSource source, ProjectionData snapshot);

    /** Replaces the fragment unless the stored one carries a higher {@code revision}. */
    void replaceOrdered(String target, UUID id, ProjectionSource source, long revision, ProjectionData snapshot);

    long refreshAndCount(String index);

    void initialize(IndexType type);
}
