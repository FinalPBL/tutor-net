package com.tutornet.marketplace.adapter.in.web;

import com.tutornet.marketplace.adapter.in.web.dto.MarketplaceDto.ChatEligibilityResponse;
import com.tutornet.marketplace.adapter.in.web.dto.MarketplaceDto.RelationshipResponse;
import com.tutornet.marketplace.application.port.in.RelationshipServicePort;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class RelationshipController {

    private final RelationshipServicePort service;
    private final CurrentUser currentUser;

    public RelationshipController(RelationshipServicePort service, CurrentUser currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    @GetMapping("/api/v1/learning-relationships/mine")
    public List<RelationshipResponse> listMine(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.listMine(currentUser.id(), page, size).stream()
                .map(RelationshipResponse::from)
                .toList();
    }

    /** Called by Messaging (sync REST) before opening a 1:1 conversation in the tutoring flow. */
    @GetMapping("/internal/v1/chat-eligibility")
    public ChatEligibilityResponse chatEligibility(@RequestParam UUID userA, @RequestParam UUID userB) {
        return new ChatEligibilityResponse(service.canChat(currentUser.id(), userA, userB));
    }
}
