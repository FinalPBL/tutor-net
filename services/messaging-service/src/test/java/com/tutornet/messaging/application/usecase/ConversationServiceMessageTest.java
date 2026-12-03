package com.tutornet.messaging.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tutornet.messaging.application.port.out.ChatEligibilityPort;
import com.tutornet.messaging.application.port.out.ChatStorePort;
import com.tutornet.messaging.application.port.out.ConversationRepositoryPort;
import com.tutornet.messaging.application.port.out.MessagingEvents;
import com.tutornet.messaging.domain.ChatMessage;
import com.tutornet.messaging.domain.Conversation;
import com.tutornet.messaging.domain.DomainException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

class ConversationServiceMessageTest {

    private static final UUID SENDER = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID RECIPIENT = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID CONVERSATION = UUID.fromString("00000000-0000-0000-0000-000000000003");
    private static final UUID MESSAGE = UUID.fromString("00000000-0000-0000-0000-000000000004");
    private static final UUID OTHER_CONVERSATION = UUID.fromString("00000000-0000-0000-0000-000000000005");
    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

    @Test
    void retryOfExistingFirestoreMessageStillEnsuresTheOutboxEvent() {
        var conversation = new Conversation(CONVERSATION, SENDER, RECIPIENT, NOW);
        var stored = new ChatMessage(MESSAGE, CONVERSATION, SENDER, "hello", NOW);
        var store = new RecordingChatStore(new ChatStorePort.MessageWrite(stored, false));
        var events = new RecordingEvents();
        var service = new ConversationService(
                new FixedConversationRepository(conversation),
                (ChatEligibilityPort) (a, b) -> true,
                store,
                events,
                (Supplier<UUID>) UUID::randomUUID,
                Clock.fixed(NOW, ZoneOffset.UTC));

        var result = service.send(SENDER, CONVERSATION, MESSAGE, "hello");

        assertThat(result.created()).isFalse();
        assertThat(result.message()).isEqualTo(stored);
        assertThat(events.messages()).containsExactly(stored);
    }

    @Test
    void sameMessageIdWithChangedPayloadIsRejectedAsConflict() {
        var conversation = new Conversation(CONVERSATION, SENDER, RECIPIENT, NOW);
        var store = new IdempotentChatStore();
        var service = service(conversation, store, new RecordingEvents());

        service.send(SENDER, CONVERSATION, MESSAGE, "hello");

        assertThatThrownBy(() -> service.send(SENDER, CONVERSATION, MESSAGE, "edited"))
                .isInstanceOfSatisfying(
                        DomainException.class, error -> assertThat(error.code()).isEqualTo("CONFLICT"));
    }

    @Test
    void sameMessageIdInDifferentConversationsGetsDifferentEventIdentity() {
        var first = new Conversation(CONVERSATION, SENDER, RECIPIENT, NOW);
        var second = new Conversation(OTHER_CONVERSATION, SENDER, RECIPIENT, NOW);
        var firstMessage = new ChatMessage(MESSAGE, first.id(), SENDER, "hello", NOW);
        var secondMessage = new ChatMessage(MESSAGE, second.id(), SENDER, "hello", NOW);

        assertThat(MessagingEventIdentity.messageSentId(first, firstMessage))
                .isNotEqualTo(MessagingEventIdentity.messageSentId(second, secondMessage));
    }

    private static ConversationService service(Conversation conversation, ChatStorePort store, MessagingEvents events) {
        return new ConversationService(
                new FixedConversationRepository(conversation),
                (ChatEligibilityPort) (a, b) -> true,
                store,
                events,
                (Supplier<UUID>) UUID::randomUUID,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private record FixedConversationRepository(Conversation conversation) implements ConversationRepositoryPort {
        @Override
        public Optional<Conversation> findBetween(UUID participantA, UUID participantB) {
            return Optional.of(conversation);
        }

        @Override
        public Optional<Conversation> findById(UUID id) {
            return id.equals(conversation.id()) ? Optional.of(conversation) : Optional.empty();
        }

        @Override
        public void insertIfAbsent(Conversation value) {}

        @Override
        public List<Conversation> findByUser(UUID userId) {
            return List.of(conversation);
        }
    }

    private static final class RecordingChatStore implements ChatStorePort {
        private final MessageWrite write;

        private RecordingChatStore(MessageWrite write) {
            this.write = write;
        }

        @Override
        public void ensureRoom(Conversation conversation) {}

        @Override
        public MessageWrite addMessage(ChatMessage message) {
            return write;
        }

        @Override
        public String signInToken(UUID userId) {
            return "token";
        }
    }

    private static final class IdempotentChatStore implements ChatStorePort {
        private final Map<String, ChatMessage> messages = new HashMap<>();

        @Override
        public void ensureRoom(Conversation conversation) {}

        @Override
        public MessageWrite addMessage(ChatMessage message) {
            return addMessage(null, message);
        }

        @Override
        public MessageWrite addMessage(Conversation conversation, ChatMessage message) {
            String key = message.conversationId() + ":" + message.id();
            ChatMessage existing = messages.get(key);
            if (existing != null) {
                if (!existing.senderUserId().equals(message.senderUserId())
                        || !existing.text().equals(message.text())) {
                    throw DomainException.conflict("messageId", "messageId is already used with different content");
                }
                return new MessageWrite(existing, false);
            }
            messages.put(key, message);
            return new MessageWrite(message, true);
        }

        @Override
        public String signInToken(UUID userId) {
            return "token";
        }
    }

    private static final class RecordingEvents implements MessagingEvents {
        private final List<ChatMessage> messages = new ArrayList<>();

        @Override
        public void messageSent(Conversation conversation, ChatMessage message) {
            messages.add(message);
        }

        private List<ChatMessage> messages() {
            return messages;
        }
    }
}
