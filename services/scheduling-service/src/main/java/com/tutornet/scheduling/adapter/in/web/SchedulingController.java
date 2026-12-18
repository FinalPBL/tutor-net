package com.tutornet.scheduling.adapter.in.web;

import com.tutornet.scheduling.application.port.in.SchedulingOperations;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class SchedulingController {
    private final SchedulingOperations operations;

    public SchedulingController(SchedulingOperations operations) {
        this.operations = operations;
    }

    public record PublishAvailabilityRequest(
            @NotNull Instant startsAt,
            @NotNull Instant endsAt,
            @NotNull String timeZone) {}

    public record BookSessionRequest(
            @NotNull UUID relationshipId, @NotNull UUID availabilityId) {}

    public record CancelRequest(@Size(max = 1000) String reason) {}

    public record CompletionRequest(@NotNull Boolean completed) {}

    @PostMapping("/availability")
    public ResponseEntity<com.tutornet.scheduling.domain.Availability> publish(
            @Valid @RequestBody PublishAvailabilityRequest request) {
        var availability =
                operations.publishAvailability(request.startsAt(), request.endsAt(), zone(request.timeZone()));
        return ResponseEntity.created(URI.create("/api/v1/availability/" + availability.id()))
                .body(availability);
    }

    @GetMapping("/tutors/{tutorUserId}/availability")
    public List<com.tutornet.scheduling.domain.Availability> listAvailability(
            @PathVariable UUID tutorUserId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return operations.listAvailability(tutorUserId, page, size);
    }

    @DeleteMapping("/availability/{availabilityId}")
    public ResponseEntity<Void> cancelAvailability(@PathVariable UUID availabilityId) {
        operations.cancelAvailability(availabilityId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/sessions")
    public ResponseEntity<com.tutornet.scheduling.domain.Session> request(
            @Valid @RequestBody BookSessionRequest request) {
        var session = operations.requestSession(request.relationshipId(), request.availabilityId());
        return ResponseEntity.status(HttpStatus.CREATED)
                .location(URI.create("/api/v1/sessions/" + session.id()))
                .body(session);
    }

    @GetMapping("/sessions")
    public List<com.tutornet.scheduling.domain.Session> listSessions(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return operations.listSessions(page, size);
    }

    @GetMapping("/internal/review-eligibility")
    public com.tutornet.scheduling.application.port.in.ReviewEligibilityEvidence reviewEligibility(
            @RequestParam UUID learningRelationshipId) {
        return operations.reviewEligibility(learningRelationshipId);
    }

    @GetMapping("/sessions/{sessionId}")
    public com.tutornet.scheduling.domain.Session get(@PathVariable UUID sessionId) {
        return operations.getSession(sessionId);
    }

    @PostMapping("/sessions/{sessionId}/confirm")
    public com.tutornet.scheduling.domain.Session confirm(@PathVariable UUID sessionId) {
        return operations.confirmSession(sessionId);
    }

    @PostMapping("/sessions/{sessionId}/cancel")
    public com.tutornet.scheduling.domain.Session cancel(
            @PathVariable UUID sessionId, @Valid @RequestBody(required = false) CancelRequest request) {
        return operations.cancelSession(sessionId, request == null ? null : request.reason());
    }

    @PostMapping("/sessions/{sessionId}/completion")
    public com.tutornet.scheduling.domain.Session completion(
            @PathVariable UUID sessionId, @Valid @RequestBody CompletionRequest request) {
        return operations.confirmCompletion(sessionId, request.completed());
    }

    private static ZoneId zone(String value) {
        try {
            return ZoneId.of(value);
        } catch (RuntimeException e) {
            throw new com.tutornet.scheduling.domain.SchedulingFailure(
                    com.tutornet.scheduling.domain.SchedulingFailure.Kind.INVALID,
                    "timeZone must be a valid IANA zone");
        }
    }
}
