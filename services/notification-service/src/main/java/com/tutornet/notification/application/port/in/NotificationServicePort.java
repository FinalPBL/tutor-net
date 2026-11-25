package com.tutornet.notification.application.port.in;

import com.tutornet.notification.domain.IncomingEvent;
import com.tutornet.notification.domain.Notification;
import java.util.List;
import java.util.UUID;

public interface NotificationServicePort {

    /** Stores the notification an event calls for. False if it needs none or was already stored (redelivery). */
    boolean receive(IncomingEvent event);

    List<Notification> listMine(UUID userId, int page, int size);

    long unreadCount(UUID userId);

    void markRead(UUID userId, UUID notificationId);

    void markAllRead(UUID userId);
}
