package com.tutornet.marketplace.adapter.out.persistence;

import com.tutornet.marketplace.application.port.out.QuotaCompensationRecovery;
import com.tutornet.marketplace.application.port.out.QuotaEntitlementPort;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class JpaQuotaCompensationRecovery implements QuotaCompensationRecovery {
    private final QuotaCompensationRepository repository;
    private final QuotaEntitlementPort quota;

    public JpaQuotaCompensationRecovery(QuotaCompensationRepository repository, QuotaEntitlementPort quota) {
        this.repository = repository;
        this.quota = quota;
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void prepare(UUID userId, UUID requestId, String resourceType, UUID resourceId, Instant at) {
        var row = repository
                .findByUserIdAndRequestIdAndResourceTypeAndResourceId(userId, requestId, resourceType, resourceId)
                .orElseGet(() -> repository.save(
                        new QuotaCompensationJpaEntity(userId, requestId, resourceType, resourceId, at)));
        try {
            // Uses only the current request's validated bearer; no token is stored in the journal.
            quota.compensate(row.getUserId(), row.getRequestId(), row.getResourceType(), row.getResourceId());
            row.completed(at);
            repository.save(row);
        } catch (RuntimeException unavailable) {
            // Keep PENDING for a later authenticated retry; never invent a service identity.
        }
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markRemoteConsumed(UUID userId, UUID requestId, String resourceType, UUID resourceId, Instant at) {
        repository
                .findByUserIdAndRequestIdAndResourceTypeAndResourceId(userId, requestId, resourceType, resourceId)
                .orElseThrow(() -> new IllegalStateException("Quota intent missing after remote consume"))
                .markRemoteConsumed(at);
    }

    @Override
    @Transactional
    public void markCommitted(UUID userId, UUID requestId, String resourceType, UUID resourceId, Instant at) {
        repository
                .findByUserIdAndRequestIdAndResourceTypeAndResourceId(userId, requestId, resourceType, resourceId)
                .orElseThrow(() -> new IllegalStateException("Quota intent missing before local commit"))
                .markCommitted(at);
    }

    @Override
    @Transactional
    public void recoverForUser(UUID userId, Instant at) {
        for (var row : repository.findByUserIdAndRemoteConsumedAtNotNullAndCommittedAtNull(userId)) {
            try {
                quota.compensate(row.getUserId(), row.getRequestId(), row.getResourceType(), row.getResourceId());
                row.completed(at);
                repository.save(row);
            } catch (RuntimeException unavailable) {
                // Remain pending; the current authenticated bearer or remote state is not sufficient.
            }
        }
    }
}
