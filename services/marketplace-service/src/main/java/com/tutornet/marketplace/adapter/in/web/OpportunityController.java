package com.tutornet.marketplace.adapter.in.web;

import com.tutornet.marketplace.adapter.in.web.dto.MarketplaceDto.CreateOpportunityRequest;
import com.tutornet.marketplace.adapter.in.web.dto.MarketplaceDto.OpportunityResponse;
import com.tutornet.marketplace.application.port.in.OpportunityServicePort;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/opportunities")
public class OpportunityController {

    private final OpportunityServicePort service;
    private final CurrentUser currentUser;

    public OpportunityController(OpportunityServicePort service, CurrentUser currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    @PostMapping
    public ResponseEntity<OpportunityResponse> create(@RequestBody CreateOpportunityRequest request) {
        OpportunityResponse body =
                OpportunityResponse.from(service.create(currentUser.requireRole("LEARNER"), request.toDetails()));
        return ResponseEntity.status(HttpStatus.CREATED).body(body);
    }

    /** Open requests, newest first, optionally narrowed to one subject and/or grade. */
    @GetMapping
    public List<OpportunityResponse> listOpen(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) UUID subjectId,
            @RequestParam(required = false) UUID gradeId) {
        return service.listOpen(page, size, subjectId, gradeId).stream()
                .map(OpportunityResponse::from)
                .toList();
    }

    @GetMapping("/mine")
    public List<OpportunityResponse> listMine() {
        return service.listMine(currentUser.requireRole("LEARNER")).stream()
                .map(OpportunityResponse::from)
                .toList();
    }

    @PutMapping("/{id}")
    public OpportunityResponse update(@PathVariable UUID id, @RequestBody CreateOpportunityRequest request) {
        return OpportunityResponse.from(service.update(currentUser.requireRole("LEARNER"), id, request.toDetails()));
    }

    @GetMapping("/{id}")
    public OpportunityResponse get(@PathVariable UUID id) {
        return OpportunityResponse.from(service.get(id));
    }

    @PostMapping("/{id}/cancel")
    public OpportunityResponse cancel(@PathVariable UUID id) {
        return OpportunityResponse.from(service.cancel(currentUser.requireRole("LEARNER"), id));
    }
}
