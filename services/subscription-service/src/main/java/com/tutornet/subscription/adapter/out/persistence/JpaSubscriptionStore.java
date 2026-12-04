package com.tutornet.subscription.adapter.out.persistence;

import com.tutornet.subscription.application.port.out.SubscriptionStore;
import com.tutornet.subscription.application.port.out.QuotaUsageStore;
import com.tutornet.subscription.domain.QuotaPolicy;
import java.time.Instant;
import com.tutornet.subscription.domain.Subscription;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Repository;

@Repository
public class JpaSubscriptionStore implements SubscriptionStore, QuotaUsageStore {
    private final SubscriptionSpringDataRepository repository;
    private final QuotaConsumptionRepository consumptionRepository;

    public JpaSubscriptionStore(SubscriptionSpringDataRepository repository, QuotaConsumptionRepository consumptionRepository) {
        this.repository = repository; this.consumptionRepository = consumptionRepository;
    }

    @Override
    public Subscription findByUserId(UUID userId) {
        return repository.findByUserId(userId).orElseThrow(() -> new IllegalArgumentException("Subscription not found"))
                .toDomain();
    }

    @Override
    public void save(Subscription subscription) {
        repository.save(SubscriptionJpaEntity.from(subscription));
    }

    @Override
    @Transactional
    public boolean consumeOnce(UUID userId, UUID requestId, Instant at, QuotaPolicy policy) {
        var subscription = repository.findLockedByUserId(userId)
                .orElseThrow(() -> new IllegalArgumentException("Subscription not found"));
        try {
            if (subscription.getQuotaEpochId() == null) throw new IllegalStateException("Quota epoch is unavailable");
            consumptionRepository.saveAndFlush(new QuotaConsumptionJpaEntity(subscription.getId(), subscription.getQuotaEpochId(), requestId, at));
        } catch (DataIntegrityViolationException duplicate) {
            return consumptionRepository.findBySubscriptionIdAndRequestId(subscription.getId(), requestId)
                    .map(existing -> !existing.compensated() && !existing.cancelled())
                    .orElseThrow(() -> new IllegalStateException("Quota request state is uncertain"));
        }
        subscription.consumeOne();
        repository.save(subscription);
        return true;
    }

    @Override
    @Transactional
    public boolean compensateOnce(UUID userId, UUID requestId, Instant at) {
        var subscription = repository.findLockedByUserId(userId)
                .orElseThrow(() -> new IllegalStateException("Subscription not found for compensation"));
        if (subscription.getQuotaEpochId() == null) {
            throw new IllegalStateException("Quota epoch is unavailable");
        }
        var consumption = consumptionRepository.findBySubscriptionIdAndRequestId(subscription.getId(), requestId)
                .orElseGet(() -> {
                    var cancelled = QuotaConsumptionJpaEntity.cancelled(
                            subscription.getId(), subscription.getQuotaEpochId(), requestId, at);
                    return consumptionRepository.saveAndFlush(cancelled);
                });
        if (consumption.cancelled()) return true;
        if (consumption.compensated()) return true;
        if (subscription.getQuotaEpochId() == null || !subscription.getQuotaEpochId().equals(consumption.getQuotaEpochId())) {
            throw new IllegalStateException("Quota consumption belongs to an unknown or different quota epoch");
        }
        consumption.markCompensated(at);
        repository.save(SubscriptionJpaEntity.from(subscription.toDomain().refundOne(at)));
        consumptionRepository.save(consumption);
        return true;
    }
}
