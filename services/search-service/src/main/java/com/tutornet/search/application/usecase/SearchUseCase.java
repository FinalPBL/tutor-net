package com.tutornet.search.application.usecase;

import com.tutornet.search.application.port.in.SearchOperations;
import com.tutornet.search.application.port.out.SearchIndex;
import com.tutornet.search.domain.*;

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
}
