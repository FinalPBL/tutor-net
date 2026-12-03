package com.tutornet.notification.adapter.out.persistence;

import com.tutornet.notification.adapter.out.persistence.entity.NotificationJpaEntity;
import com.tutornet.notification.adapter.out.persistence.repository.NotificationSpringDataRepository;
import com.tutornet.notification.application.port.out.NotificationRepositoryPort;
import com.tutornet.notification.domain.Notification;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Component
public class NotificationPersistenceAdapter implements NotificationRepositoryPort {

    private static final TypeReference<Map<String, String>> DATA = new TypeReference<>() {};

    private final NotificationSpringDataRepository repository;
    private final ObjectMapper json;

    public NotificationPersistenceAdapter(NotificationSpringDataRepository repository, ObjectMapper json) {
        this.repository = repository;
        this.json = json;
    }

    @Override
    public boolean insertIfAbsent(Notification n) {
        return repository.insertIfAbsent(
                        n.id(),
                        n.recipientUserId(),
                        n.type().name(),
                        n.title(),
                        n.body(),
                        json.writeValueAsString(n.data()),
                        n.sourceService(),
                        n.sourceEventType(),
                        n.sourceEventId(),
                        n.createdAt())
                == 1;
    }

    @Override
    public boolean refreshUnreadChat(Notification n) {
        String conversationId = n.data().get("conversationId");
        if (conversationId == null) return false;
        return repository.refreshUnreadChat(
                        n.recipientUserId(),
                        conversationId,
                        json.writeValueAsString(n.data()),
                        n.sourceEventId(),
                        n.data().get("sentAt"),
                        n.createdAt())
                > 0;
    }

    @Override
    public List<Notification> findByRecipient(UUID recipientUserId, int page, int size) {
        return repository
                .findByRecipientUserIdOrderByCreatedAtDescIdDesc(recipientUserId, PageRequest.of(page, size))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public long countUnread(UUID recipientUserId) {
        return repository.countByRecipientUserIdAndReadAtIsNull(recipientUserId);
    }

    @Override
    public boolean markRead(UUID recipientUserId, UUID notificationId, Instant now) {
        return repository.markRead(recipientUserId, notificationId, now) == 1
                || repository.existsByIdAndRecipientUserId(notificationId, recipientUserId);
    }

    @Override
    public void markAllRead(UUID recipientUserId, Instant now) {
        repository.markAllRead(recipientUserId, now);
    }

    private Notification toDomain(NotificationJpaEntity e) {
        return new Notification(
                e.id,
                e.recipientUserId,
                Notification.Type.valueOf(e.type),
                e.title,
                e.body,
                json.readValue(e.payload, DATA),
                e.sourceService,
                e.sourceEventType,
                e.sourceEventId,
                e.readAt,
                e.createdAt);
    }
}
