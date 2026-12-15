package com.tutornet.search.application.port.in;

import com.tutornet.search.domain.IndexType;
import com.tutornet.search.domain.SearchCriteria;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface SearchOperations {
    Page search(IndexType type, SearchCriteria criteria);

    TutorSnapshot tutorSnapshot(SearchCriteria criteria, UUID actor, String cursor);

    record Page(List<Map<String, Object>> items, int page, int size, boolean hasNext) {}

    record TutorSnapshot(List<Map<String, Object>> items, long total, String nextCursor) {}
}
