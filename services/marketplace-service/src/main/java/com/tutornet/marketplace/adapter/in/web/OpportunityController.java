package com.tutornet.marketplace.adapter.in.web;

import com.tutornet.marketplace.adapter.in.web.dto.MarketplaceDto.CreateOpportunityRequest;
import com.tutornet.marketplace.adapter.in.web.dto.MarketplaceDto.OpportunityResponse;
import com.tutornet.marketplace.application.usecase.OpportunityService;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/opportunities")
public class OpportunityController {

    private final OpportunityService service;
    private final CurrentUser currentUser;

    public OpportunityController(OpportunityService service, CurrentUser currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    @PostMapping
    public ResponseEntity<OpportunityResponse> create(
            @RequestHeader(value = "Idempotency-Key", required = false) UUID idempotencyKey,
            @RequestBody CreateOpportunityRequest request) {
        UUID learner = currentUser.requireRole("LEARNER");
        OpportunityResponse body = OpportunityResponse.from(
                idempotencyKey == null
                        ? service.create(learner, request.toDetails())
                        : service.create(learner, request.toDetails(), idempotencyKey));
        return ResponseEntity.status(HttpStatus.CREATED).body(body);
    }

    /** Open requests, newest first. */
    @GetMapping
    public List<OpportunityResponse> listOpen(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.listOpen(page, size).stream()
                .map(OpportunityResponse::from)
                .toList();
    }

    @GetMapping("/mine")
    public List<OpportunityResponse> listMine(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.listMine(currentUser.requireRole("LEARNER"), page, size).stream()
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
