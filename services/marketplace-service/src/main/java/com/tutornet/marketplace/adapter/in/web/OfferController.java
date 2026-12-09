package com.tutornet.marketplace.adapter.in.web;

import com.tutornet.marketplace.adapter.in.web.dto.MarketplaceDto.OfferResponse;
import com.tutornet.marketplace.adapter.in.web.dto.MarketplaceDto.RelationshipResponse;
import com.tutornet.marketplace.adapter.in.web.dto.MarketplaceDto.SubmitOfferRequest;
import com.tutornet.marketplace.application.port.in.OfferServicePort;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class OfferController {

    private final OfferServicePort service;
    private final CurrentUser currentUser;

    public OfferController(OfferServicePort service, CurrentUser currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    /** A tutor applies to a request. */
    @PostMapping("/opportunities/{opportunityId}/offers")
    public ResponseEntity<OfferResponse> submit(
            @PathVariable UUID opportunityId, @RequestBody(required = false) SubmitOfferRequest request) {
        String message = request == null ? null : request.message();
        OfferResponse body =
                OfferResponse.from(service.submit(currentUser.requireRole("TUTOR"), opportunityId, message));
        return ResponseEntity.status(HttpStatus.CREATED).body(body);
    }

    /** The learner who posted the request sees its offers. */
    @GetMapping("/opportunities/{opportunityId}/offers")
    public List<OfferResponse> listForOpportunity(
            @PathVariable UUID opportunityId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.listForOpportunity(currentUser.requireRole("LEARNER"), opportunityId, page, size).stream()
                .map(OfferResponse::from)
                .toList();
    }

    @GetMapping("/offers/mine")
    public List<OfferResponse> listMine(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.listMine(currentUser.requireRole("TUTOR"), page, size).stream()
                .map(OfferResponse::from)
                .toList();
    }

    @PostMapping("/offers/{offerId}/accept")
    public ResponseEntity<RelationshipResponse> accept(@PathVariable UUID offerId) {
        RelationshipResponse body =
                RelationshipResponse.from(service.accept(currentUser.requireRole("LEARNER"), offerId));
        return ResponseEntity.status(HttpStatus.CREATED).body(body);
    }

    @PostMapping("/offers/{offerId}/reject")
    public OfferResponse reject(@PathVariable UUID offerId) {
        return OfferResponse.from(service.reject(currentUser.requireRole("LEARNER"), offerId));
    }
}
