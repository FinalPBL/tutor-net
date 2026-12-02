package com.tutornet.messaging.application.port.out;

import com.tutornet.messaging.domain.Conversation;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ConversationRepositoryPort {

    Optional<Conversation> findBetween(UUID participantA, UUID participantB);

    /** No-op when the pair already has a conversation (two users opening at the same time). */
    void insertIfAbsent(Conversation conversation);

    List<Conversation> findByUser(UUID userId);

    Optional<Conversation> findById(UUID id);
}
