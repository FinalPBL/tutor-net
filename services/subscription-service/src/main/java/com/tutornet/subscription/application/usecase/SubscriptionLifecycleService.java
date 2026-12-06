package com.tutornet.subscription.application.usecase;

import com.tutornet.subscription.application.port.out.SubscriptionStore;
import com.tutornet.subscription.domain.Plan;
import com.tutornet.subscription.domain.QuotaPolicy;
import com.tutornet.subscription.domain.Subscription;
import com.tutornet.subscription.domain.SubscriptionStatus;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SubscriptionLifecycleService {
    private final SubscriptionStore store;
    private final QuotaPolicy policy;

    public SubscriptionLifecycleService(SubscriptionStore store, QuotaPolicy policy) {
        this.store = store;
        this.policy = policy;
    }

    @Transactional
    public Subscription changePlan(UUID userId, Plan plan, Instant now) {
        var current = store.findByUserId(userId);
        if (current.status() == SubscriptionStatus.ACTIVE && current.plan() == plan) {
            return current;
        }
        var changed = current.changePlan(plan, policy, now);
        store.save(changed);
        return changed;
    }

    @Transactional(readOnly = true)
    public Subscription current(UUID userId) {
        return store.findByUserId(userId);
    }

    @Transactional
    public Subscription expire(UUID userId, Instant now) {
        var current = store.findByUserId(userId);
        var expired = current.expire(now);
        store.save(expired);
        return expired;
    }
}
