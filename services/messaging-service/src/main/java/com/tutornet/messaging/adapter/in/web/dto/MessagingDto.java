package com.tutornet.messaging.adapter.in.web.dto;

import com.tutornet.messaging.domain.ChatMessage;
import com.tutornet.messaging.domain.Conversation;
import jakarta.validation.constraints.NotNull;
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

    /**
     * {@code messageId} is chosen by the client (a new UUID per message); sending it again is safe and does not
     * duplicate the message.
     */
    public record SendMessageRequest(
            @NotNull UUID messageId, @NotNull String text) {}

    public record MessageResponse(UUID id, UUID conversationId, UUID senderUserId, Instant sentAt) {
        public static MessageResponse of(ChatMessage m) {
            return new MessageResponse(m.id(), m.conversationId(), m.senderUserId(), m.sentAt());
        }
    }
}
