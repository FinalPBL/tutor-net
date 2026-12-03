package com.tutornet.notification.application.port.out;

import com.tutornet.notification.domain.Notification;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface NotificationRepositoryPort {

    /** False if a notification for the same (source event, recipient, type) already exists. */
    boolean insertIfAbsent(Notification notification);

    /**
     * If the recipient still has an unread NEW_MESSAGE for the same conversation (data.conversationId), moves it to
     * this newer message (data, source event, time) and returns true; otherwise changes nothing and returns false.
     */
    boolean refreshUnreadChat(Notification latest);

    List<Notification> findByRecipient(UUID recipientUserId, int page, int size);

    long countUnread(UUID recipientUserId);

    /** False if the recipient has no such notification. Already-read notifications keep their read time. */
    boolean markRead(UUID recipientUserId, UUID notificationId, Instant now);

    void markAllRead(UUID recipientUserId, Instant now);
}
