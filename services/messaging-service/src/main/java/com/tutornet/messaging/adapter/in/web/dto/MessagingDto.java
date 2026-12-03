package com.tutornet.messaging.adapter.in.web.dto;

import com.tutornet.messaging.domain.Conversation;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class MessagingDto {

    private MessagingDto() {}

    public record OpenConversationRequest(@NotNull UUID peerUserId) {}

    /** {@code id} is also the Firestore document id: conversations/{id}/messages. */
    public record ConversationResponse(UUID id, UUID peerUserId, Instant createdAt) {
        public static ConversationResponse of(Conversation c, UUID me) {
            return new ConversationResponse(c.id(), c.peerOf(me), c.createdAt());
        }
    }

    /** Pass to Firebase signInWithCustomToken. Valid for one hour. */
    public record ChatTokenResponse(String token) {}

    public record SendMessageRequest(
            @NotNull UUID messageId,
            @NotBlank @Size(max = 4000) String text) {}

    public record MessageResponse(UUID messageId, UUID conversationId, UUID senderUserId, String text, Instant sentAt) {
        public static MessageResponse of(com.tutornet.messaging.domain.ChatMessage message) {
            return new MessageResponse(
                    message.id(), message.conversationId(), message.senderUserId(), message.text(), message.sentAt());
        }
    }
}
