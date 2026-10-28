package com.tutornet.search.application.port.in;

import com.tutornet.search.domain.IndexType;
import com.tutornet.search.domain.SearchCriteria;
import java.util.List;
import java.util.Map;

public interface SearchOperations {
    Page search(IndexType type, SearchCriteria criteria);

    record Page(List<Map<String, Object>> items, int page, int size, boolean hasNext) {}
}
