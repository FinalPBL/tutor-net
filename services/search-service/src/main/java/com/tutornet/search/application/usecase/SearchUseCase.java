package com.tutornet.search.application.usecase;

import com.tutornet.search.application.port.in.SearchOperations;
import com.tutornet.search.application.port.out.SearchIndex;
import com.tutornet.search.domain.*;
import java.util.UUID;

public class SearchUseCase implements SearchOperations {
    private final SearchIndex index;

    public SearchUseCase(SearchIndex index) {
        this.index = index;
    }

    @Override
    public Page search(IndexType type, SearchCriteria criteria) {
        criteria.validateFor(type);
        return index.search(type, criteria);
    }

    @Override
    public TutorSnapshot tutorSnapshot(SearchCriteria criteria, UUID actor, String cursor) {
        if (actor == null || criteria.page() != 0 || !"id".equals(criteria.sort())) {
            throw new IllegalArgumentException("Snapshot requires an authenticated actor and ID order");
        }
        return index.tutorSnapshot(criteria, actor, cursor);
    }
}
