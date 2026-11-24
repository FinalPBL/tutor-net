package com.tutornet.search.adapter.in.web;

import com.tutornet.search.application.port.in.RebuildOperations;
import com.tutornet.search.domain.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/internal/v1/search/index-rebuilds")
@ConditionalOnProperty(prefix = "search", name = "enabled", havingValue = "true")
public class RebuildController {
    private final RebuildOperations operations;

    public RebuildController(RebuildOperations operations) {
        this.operations = operations;
    }

    public record Start(@NotNull IndexType indexType) {}

    @PostMapping
    public ResponseEntity<RebuildJob> start(@Valid @RequestBody Start request) {
        var job = operations.start(request.indexType());
        return ResponseEntity.accepted()
                .location(URI.create("/internal/v1/search/index-rebuilds/" + job.id()))
                .body(job);
    }

    @GetMapping("/{id}")
    public RebuildJob get(@PathVariable UUID id) {
        return operations.get(id);
    }

    @GetMapping
    public List<RebuildJob> list(
            @RequestParam(required = false) IndexType indexType,
            @RequestParam(required = false) RebuildJob.Status status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return operations.list(indexType, status, page, size);
    }
}
