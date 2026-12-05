package com.tutornet.subscription.application.port.out;

import com.tutornet.subscription.domain.Subscription;
import java.util.UUID;

public interface SubscriptionStore {
    Subscription findByUserId(UUID userId);

    void save(Subscription subscription);
}
