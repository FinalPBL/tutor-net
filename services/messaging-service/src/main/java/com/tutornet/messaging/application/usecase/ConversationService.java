package com.tutornet.messaging.application.usecase;

import com.tutornet.messaging.application.port.in.ConversationServicePort;
import com.tutornet.messaging.application.port.out.ChatEligibilityPort;
import com.tutornet.messaging.application.port.out.ChatStorePort;
import com.tutornet.messaging.application.port.out.ConversationRepositoryPort;
import com.tutornet.messaging.application.port.out.MessagingEvents;
import com.tutornet.messaging.domain.ChatMessage;
import com.tutornet.messaging.domain.Conversation;
import com.tutornet.messaging.domain.DomainException;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ConversationService implements ConversationServicePort {

    private final ConversationRepositoryPort conversations;
    private final ChatEligibilityPort eligibility;
    private final ChatStorePort chatStore;
    private final MessagingEvents events;
    private final Supplier<UUID> ids;
    private final Clock clock;

    public ConversationService(
            ConversationRepositoryPort conversations,
            ChatEligibilityPort eligibility,
            ChatStorePort chatStore,
            MessagingEvents events,
            Supplier<UUID> ids,
            Clock clock) {
        this.conversations = conversations;
        this.eligibility = eligibility;
        this.chatStore = chatStore;
        this.events = events;
        this.ids = ids;
        this.clock = clock;
    }

    @Override
    @Transactional
    public Opened open(UUID callerUserId, UUID peerUserId) {
        if (peerUserId == null) throw DomainException.invalid("peerUserId", "peerUserId is required");
        Conversation wanted = Conversation.between(ids.get(), callerUserId, peerUserId, clock.instant());
        boolean created = conversations
                .findBetween(wanted.participantA(), wanted.participantB())
                .isEmpty();
        // ponytail: eligibility is checked only when opening; an existing conversation stays open.
        if (created) {
            if (!eligibility.canChat(callerUserId, peerUserId)) {
                throw DomainException.forbidden("You can only chat with a tutor or learner you are matched with");
            }
            conversations.insertIfAbsent(wanted);
        }
        Conversation conversation = conversations
                .findBetween(wanted.participantA(), wanted.participantB())
                .orElseThrow();
        // Inside the transaction: if Firestore fails the new row rolls back, and a retry re-syncs the room.
        chatStore.ensureRoom(conversation);
        return new Opened(conversation, created);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Conversation> listMine(UUID callerUserId) {
        return conversations.findByUser(callerUserId);
    }

    @Override
    public String chatToken(UUID callerUserId) {
        return chatStore.signInToken(callerUserId);
    }

    @Override
    @Transactional
    public Sent send(UUID senderUserId, UUID conversationId, UUID messageId, String text) {
        Conversation conversation = conversations
                .findById(conversationId)
                .orElseThrow(() -> DomainException.notFound("Conversation not found"));
        conversation.requireMember(senderUserId);
        ChatMessage requested = new ChatMessage(messageId, conversationId, senderUserId, text, clock.instant());
        ChatStorePort.MessageWrite write = chatStore.addMessage(conversation, requested);

        // Always ensure the deterministic outbox event, including when Firestore reports an existing message.
        // This repairs a retry after a PostgreSQL transaction failed after the Firestore commit.
        events.messageSent(conversation, write.message());
        return new Sent(write.message(), write.created());
    }
}
