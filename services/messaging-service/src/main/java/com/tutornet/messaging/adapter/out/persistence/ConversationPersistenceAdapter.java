package com.tutornet.messaging.adapter.out.persistence;

import com.tutornet.messaging.adapter.out.persistence.entity.ConversationJpaEntity;
import com.tutornet.messaging.adapter.out.persistence.repository.ConversationSpringDataRepository;
import com.tutornet.messaging.application.port.out.ConversationRepositoryPort;
import com.tutornet.messaging.domain.Conversation;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class ConversationPersistenceAdapter implements ConversationRepositoryPort {

    private final ConversationSpringDataRepository repository;

    public ConversationPersistenceAdapter(ConversationSpringDataRepository repository) {
        this.repository = repository;
    }

    @Override
    public Optional<Conversation> findBetween(UUID participantA, UUID participantB) {
        return repository
                .findByParticipantAAndParticipantB(participantA, participantB)
                .map(ConversationPersistenceAdapter::toDomain);
    }

    @Override
    public void insertIfAbsent(Conversation c) {
        repository.insertIfAbsent(c.id(), c.participantA(), c.participantB(), c.createdAt());
    }

    @Override
    public List<Conversation> findByUser(UUID userId) {
        return repository.findByUser(userId).stream()
                .map(ConversationPersistenceAdapter::toDomain)
                .toList();
    }

    @Override
    public Optional<Conversation> findById(UUID id) {
        return repository.findById(id).map(ConversationPersistenceAdapter::toDomain);
    }

    private static Conversation toDomain(ConversationJpaEntity e) {
        return new Conversation(e.getId(), e.getParticipantA(), e.getParticipantB(), e.getCreatedAt());
    }
}
