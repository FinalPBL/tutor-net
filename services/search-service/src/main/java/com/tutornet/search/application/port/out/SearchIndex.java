package com.tutornet.search.application.port.out;

import com.tutornet.search.application.port.in.SearchOperations.Page;
import com.tutornet.search.domain.*;
import java.util.UUID;

public interface SearchIndex {
    Page search(IndexType type, SearchCriteria criteria);

    void create(IndexType type, String index);

    String current(IndexType type);

    void switchAlias(IndexType type, String expectedSource, String target);

    void apply(String target, ProjectionChange change);

    void replaceLegacyProfile(String target, UUID id, ProjectionData.Profile profile);

    long refreshAndCount(String index);

    void initialize(IndexType type);
}
