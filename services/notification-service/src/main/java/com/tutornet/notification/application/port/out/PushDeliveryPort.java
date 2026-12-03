package com.tutornet.notification.application.port.out;

import com.tutornet.notification.domain.Notification;

public interface PushDeliveryPort {
    void deliver(Notification notification);
}
