package com.tutornet.messaging.adapter.in.web;

import com.tutornet.messaging.adapter.in.web.dto.MessagingDto.ChatTokenResponse;
import com.tutornet.messaging.adapter.in.web.dto.MessagingDto.ConversationResponse;
import com.tutornet.messaging.adapter.in.web.dto.MessagingDto.OpenConversationRequest;
import com.tutornet.messaging.application.port.in.ConversationServicePort;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

// Conversations, message announcements and Firebase sign-in. Clients write and read messages in
// Firestore.
@RestController
public class ConversationController {

    private final ConversationServicePort service;
    private final CurrentUser currentUser;

    public ConversationController(ConversationServicePort service, CurrentUser currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    @PostMapping("/api/v1/conversations")
    public ResponseEntity<ConversationResponse> open(@Valid @RequestBody OpenConversationRequest request) {
        UUID me = currentUser.id();
        var opened = service.open(me, request.peerUserId());
        return ResponseEntity.status(opened.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(ConversationResponse.of(opened.conversation(), me));
    }

    @GetMapping("/api/v1/conversations")
    public List<ConversationResponse> listMine() {
        UUID me = currentUser.id();
        return service.listMine(me).stream()
                .map(c -> ConversationResponse.of(c, me))
                .toList();
    }

    @PostMapping("/api/v1/chat-token")
    public ChatTokenResponse chatToken() {
        return new ChatTokenResponse(service.chatToken(currentUser.id()));
    }

    // 202 once the message is announced. The client writes the message to Firestore first.
    @PostMapping("/api/v1/conversations/{conversationId}/messages/{messageId}/notify")
    public ResponseEntity<Void> notifySent(@PathVariable UUID conversationId, @PathVariable UUID messageId) {
        service.notifySent(currentUser.id(), conversationId, messageId);
        return ResponseEntity.accepted().build();
    }
}
