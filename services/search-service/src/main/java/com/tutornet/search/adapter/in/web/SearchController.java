package com.tutornet.search.adapter.in.web;

import com.tutornet.search.application.port.in.SearchOperations;
import com.tutornet.search.domain.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;

@RestController
@ConditionalOnProperty(prefix = "search", name = "enabled", havingValue = "true")
public class SearchController {
    private final SearchOperations operations;

    public SearchController(SearchOperations operations) {
        this.operations = operations;
    }

    @GetMapping("/api/v1/search/tutors")
    public SearchOperations.Page tutors(@RequestParam MultiValueMap<String, String> params) {
        return operations.search(IndexType.TUTORS, criteria(params));
    }

    @GetMapping("/api/v1/search/tutors/snapshot")
    public ResponseEntity<SearchOperations.TutorSnapshot> tutorSnapshot(
            @RequestParam MultiValueMap<String, String> params, @AuthenticationPrincipal Jwt jwt) {
        var filters = new LinkedMultiValueMap<>(params);
        var cursors = filters.remove("cursor");
        if (filters.containsKey("page")
                || (cursors != null
                        && (cursors.size() != 1 || cursors.getFirst().isBlank()))) {
            throw new IllegalArgumentException("Snapshot supports one cursor and no offset");
        }
        String subject = jwt == null ? null : jwt.getSubject();
        if (subject == null) throw new IllegalArgumentException("Snapshot requires an actor");
        UUID actor = UUID.fromString(subject);
        if (!actor.toString().equals(subject)) throw new IllegalArgumentException("Invalid snapshot actor");
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(operations.tutorSnapshot(criteria(filters), actor, cursors == null ? null : cursors.getFirst()));
    }

    @GetMapping("/api/v1/search/opportunities")
    public SearchOperations.Page opportunities(@RequestParam MultiValueMap<String, String> params) {
        return operations.search(IndexType.OPPORTUNITIES, criteria(params));
    }

    private SearchCriteria criteria(MultiValueMap<String, String> p) {
        var allowed = Set.of(
                "subjectId",
                "gradeId",
                "areaId",
                "mode",
                "minPrice",
                "maxPrice",
                "currency",
                "billingUnit",
                "availableFrom",
                "availableTo",
                "minRating",
                "sort",
                "page",
                "size");
        if (!allowed.containsAll(p.keySet())) throw new IllegalArgumentException("Unknown query parameter");
        p.forEach((key, values) -> {
            if (values.stream().anyMatch(String::isBlank)
                    || (!Set.of("subjectId", "gradeId", "areaId").contains(key) && values.size() != 1))
                throw new IllegalArgumentException("Empty or repeated scalar query parameter");
        });
        return new SearchCriteria(
                ids(p, "subjectId"),
                ids(p, "gradeId"),
                ids(p, "areaId"),
                p.getFirst("mode"),
                decimal(p, "minPrice"),
                decimal(p, "maxPrice"),
                p.getFirst("currency"),
                p.getFirst("billingUnit"),
                instant(p, "availableFrom"),
                instant(p, "availableTo"),
                decimal(p, "minRating"),
                p.getFirst("sort"),
                p.containsKey("page") ? Integer.parseInt(p.getFirst("page")) : 0,
                p.containsKey("size") ? Integer.parseInt(p.getFirst("size")) : 20);
    }

    private List<UUID> ids(MultiValueMap<String, String> p, String key) {
        return p.getOrDefault(key, List.of()).stream().map(UUID::fromString).toList();
    }

    private BigDecimal decimal(MultiValueMap<String, String> p, String key) {
        return p.containsKey(key) ? new BigDecimal(p.getFirst(key)) : null;
    }

    private Instant instant(MultiValueMap<String, String> p, String key) {
        return p.containsKey(key) ? Instant.parse(p.getFirst(key)) : null;
    }
}
