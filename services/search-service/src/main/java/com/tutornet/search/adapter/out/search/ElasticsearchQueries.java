package com.tutornet.search.adapter.out.search;

import com.tutornet.search.domain.*;
import java.time.Instant;
import java.util.*;

public final class ElasticsearchQueries {
    private ElasticsearchQueries() {}

    public static Map<String, Object> build(IndexType type, SearchCriteria c, Instant now) {
        c.validateFor(type);
        var filters = new ArrayList<Map<String, Object>>();
        boolean tutor = type == IndexType.TUTORS;
        String root = tutor ? "profile" : "opportunity";
        filters.add(term(root + (tutor ? ".visible" : ".status"), tutor ? true : "OPEN"));
        if (tutor) {
            var capability = new ArrayList<Map<String, Object>>();
            terms(capability, "skills.capabilities.subjectId", c.subjectIds());
            terms(capability, "skills.capabilities.gradeIds", c.gradeIds());
            if (!capability.isEmpty()) filters.add(nested("skills.capabilities", capability));
        } else {
            terms(filters, "opportunity.subjectId", c.subjectIds());
            terms(filters, "opportunity.gradeId", c.gradeIds());
            filters.add(Map.of(
                    "bool",
                    Map.of(
                            "minimum_should_match",
                            1,
                            "should",
                            List.of(
                                    Map.of(
                                            "bool",
                                            Map.of(
                                                    "must_not",
                                                    Map.of("exists", Map.of("field", "opportunity.expiresAt")))),
                                    Map.of("range", Map.of("opportunity.expiresAt", Map.of("gt", now.toString())))))));
        }
        terms(filters, root + ".areaIds", c.areaIds());
        if (c.mode() != null) filters.add(term(root + ".modes", c.mode()));
        var price = priceFilters(tutor ? "profile.rates" : "opportunity.budget", c);
        if (!price.isEmpty()) {
            if (tutor) filters.add(nested("profile.rates", price));
            else filters.addAll(price);
        }
        if (c.availableFrom() != null) {
            String path = tutor ? "availability.windows" : "opportunity.preferredWindows";
            filters.add(nested(
                    path,
                    List.of(
                            Map.of(
                                    "range",
                                    Map.of(
                                            path + ".start",
                                            Map.of("lte", c.availableFrom().toString()))),
                            Map.of(
                                    "range",
                                    Map.of(
                                            path + ".end",
                                            Map.of("gte", c.availableTo().toString()))))));
        }
        if (c.minRating() != null)
            filters.add(Map.of("range", Map.of("reputation.averageRating", Map.of("gte", c.minRating()))));
        var sort = new ArrayList<Map<String, Object>>();
        switch (c.sort()) {
            case "price_asc", "price_desc" ->
                sort.add(Map.of(
                        "profile.rates.amount",
                        Map.of(
                                "order",
                                c.sort().equals("price_asc") ? "asc" : "desc",
                                "mode",
                                "min",
                                "missing",
                                "_last",
                                "nested",
                                Map.of("path", "profile.rates", "filter", bool(price)))));
            case "rating_desc" ->
                sort.add(Map.of("reputation.averageRating", Map.of("order", "desc", "missing", "_last")));
            case "newest" -> sort.add(Map.of("opportunity.createdAt", Map.of("order", "desc")));
            default -> {}
        }
        sort.add(Map.of("id", Map.of("order", "asc")));
        List<String> fields = tutor
                ? List.of(
                        "id",
                        "profile.fullName",
                        "profile.bio",
                        "profile.areaIds",
                        "profile.modes",
                        "profile.rates",
                        "skills.capabilities",
                        "availability.windows",
                        "reputation.averageRating",
                        "reputation.reviewCount")
                : List.of(
                        "id",
                        "opportunity.title",
                        "opportunity.subjectId",
                        "opportunity.gradeId",
                        "opportunity.areaIds",
                        "opportunity.modes",
                        "opportunity.budget",
                        "opportunity.preferredWindows",
                        "opportunity.createdAt",
                        "opportunity.expiresAt");
        int limit = (long) c.page() * c.size() + c.size() < 10_000 ? c.size() + 1 : c.size();
        return Map.of(
                "from",
                c.page() * c.size(),
                "size",
                limit,
                "query",
                bool(filters),
                "sort",
                sort,
                "track_total_hits",
                false,
                "timeout",
                "2s",
                "_source",
                Map.of("includes", fields));
    }

    private static List<Map<String, Object>> priceFilters(String path, SearchCriteria c) {
        var parts = new ArrayList<Map<String, Object>>();
        if (c.currency() != null) {
            parts.add(term(path + ".currency", c.currency()));
            parts.add(term(path + ".billingUnit", c.billingUnit()));
        }
        var bounds = new LinkedHashMap<String, Object>();
        if (c.minPrice() != null) bounds.put("gte", c.minPrice());
        if (c.maxPrice() != null) bounds.put("lte", c.maxPrice());
        if (!bounds.isEmpty()) parts.add(Map.of("range", Map.of(path + ".amount", bounds)));
        return parts;
    }

    private static Map<String, Object> term(String field, Object value) {
        return Map.of("term", Map.of(field, value));
    }

    private static void terms(List<Map<String, Object>> parts, String field, List<UUID> values) {
        if (!values.isEmpty())
            parts.add(Map.of(
                    "terms", Map.of(field, values.stream().map(UUID::toString).toList())));
    }

    private static Map<String, Object> bool(List<Map<String, Object>> filters) {
        return Map.of("bool", Map.of("filter", filters));
    }

    private static Map<String, Object> nested(String path, List<Map<String, Object>> filters) {
        return Map.of("nested", Map.of("path", path, "score_mode", "none", "query", bool(filters)));
    }
}
