package com.tutornet.notification.application.port.out;

import com.tutornet.notification.domain.Notification;
import java.util.UUID;

/** A leased queue item; the claim token fences completion by workers whose lease expired. */
public record PushDeliveryClaim(
        UUID notificationId, UUID claimToken, int attempt, int maxAttempts, Notification notification) {}
