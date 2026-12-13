package com.tutornet.notification.application.port.out;

import com.tutornet.notification.domain.Notification;

public interface PushDeliveryPort {
    PushDeliveryResult deliver(Notification notification);
}
