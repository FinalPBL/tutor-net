package com.tutornet.review.adapter.in.web;

import com.tutornet.review.application.port.in.ReviewOperations;
import com.tutornet.review.application.port.in.ReviewPage;
import com.tutornet.review.domain.Reputation;
import com.tutornet.review.domain.Review;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class ReviewController {
    private final ReviewOperations operations;

    public ReviewController(ReviewOperations operations) {
        this.operations = operations;
    }

    public record CreateReview(
            @NotNull UUID learningRelationshipId,
            @Min(1) @Max(5) int rating,
            @Size(max = 10000) String comment) {}

    public record Visibility(@NotNull Review.Status status) {}

    @PostMapping("/reviews")
    public ResponseEntity<Review> create(@Valid @RequestBody CreateReview body) {
        var r = operations.create(body.learningRelationshipId(), body.rating(), body.comment());
        return ResponseEntity.created(URI.create("/api/v1/reviews/" + r.id())).body(r);
    }

    @GetMapping("/reviews/{id}")
    public Review get(@PathVariable UUID id) {
        return operations.get(id);
    }

    @GetMapping("/tutors/{tutorId}/reviews")
    public ResponseEntity<List<Review>> list(
            @PathVariable UUID tutorId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        ReviewPage result = operations.listPage(tutorId, page, size);
        return ResponseEntity.ok()
                .header("X-Page", Integer.toString(result.page()))
                .header("X-Size", Integer.toString(result.size()))
                .header("X-Has-Next", Boolean.toString(result.hasNext()))
                .body(result.items());
    }

    @GetMapping("/tutors/{tutorId}/reputation")
    public Reputation reputation(@PathVariable UUID tutorId) {
        return operations.reputation(tutorId);
    }

    @PatchMapping("/admin/reviews/{id}/visibility")
    public Review moderate(@PathVariable UUID id, @Valid @RequestBody Visibility body) {
        return operations.moderate(id, body.status());
    }
}
