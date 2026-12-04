package com.tutornet.marketplace.adapter.out.persistence;

import com.tutornet.marketplace.application.port.out.QuotaCompensationRecovery;
import com.tutornet.marketplace.application.port.out.QuotaEntitlementPort;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Component
public class JpaQuotaCompensationRecovery implements QuotaCompensationRecovery {
    private final QuotaCompensationRepository repository;
    private final QuotaEntitlementPort quota;
    private final TransactionTemplate newTransaction;

    public JpaQuotaCompensationRecovery(QuotaCompensationRepository repository, QuotaEntitlementPort quota,
            org.springframework.transaction.PlatformTransactionManager transactionManager) {
        this.repository = repository; this.quota = quota;
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public UUID prepare(UUID userId, UUID requestId, String resourceType, UUID resourceId, Instant at) {
        var row = repository.findForUpdateByUserIdAndRequestIdAndResourceTypeAndResourceId(userId, requestId, resourceType, resourceId)
                .orElseGet(() -> repository.save(new QuotaCompensationJpaEntity(userId, requestId, resourceType, resourceId, at)));
        if (!row.fenced()) throw new IllegalStateException("Quota intent has no recovery fence");
        if (row.committed()) throw new IllegalStateException("Quota intent is already committed");
        row.claim(at);
        repository.saveAndFlush(row);
        return row.attemptToken();
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markRemoteConsumed(UUID userId, UUID requestId, String resourceType, UUID resourceId, UUID attemptToken, Instant at) {
        repository.findForUpdateByUserIdAndRequestIdAndResourceTypeAndResourceId(userId, requestId, resourceType, resourceId)
                .orElseThrow(() -> new IllegalStateException("Quota intent missing after remote consume"))
                .markRemoteConsumed(attemptToken, at);
    }

    @Override
    @Transactional
    public void markCommitted(UUID userId, UUID requestId, String resourceType, UUID resourceId, UUID attemptToken, Instant at) {
        repository.findForUpdateByUserIdAndRequestIdAndResourceTypeAndResourceId(userId, requestId, resourceType, resourceId)
                .orElseThrow(() -> new IllegalStateException("Quota intent missing before local commit"))
                .markCommitted(attemptToken, at);
    }

    @Override
    public void recoverForUser(UUID userId, Instant at) {
        for (var candidate : repository.findByUserIdAndCommittedAtNull(userId)) {
            UUID token = claimForRecovery(candidate, at);
            if (token == null) continue;
            try {
                // Uses only the current authenticated bearer; no token is stored in the journal.
                quota.compensate(candidate.getUserId(), candidate.getRequestId(), candidate.getResourceType(), candidate.getResourceId());
                completeRecovery(candidate, token, at);
            } catch (RuntimeException unavailable) {
                // Remain pending; the current authenticated bearer or remote state is not sufficient.
            }
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    UUID claimForRecovery(UUID userId, UUID requestId, String resourceType, UUID resourceId, Instant at) {
        return newTransaction.execute(status -> {
            var row = repository.findForUpdateByUserIdAndRequestIdAndResourceTypeAndResourceId(
                    userId, requestId, resourceType, resourceId).orElseThrow();
            if (!row.fenced() || row.committed() || row.getStatus() == QuotaCompensationJpaEntity.Status.COMPLETED
                    || row.leaseActive(at)) return null;
            row.claim(at);
            repository.saveAndFlush(row);
            return row.attemptToken();
        });
    }

    private UUID claimForRecovery(QuotaCompensationJpaEntity row, Instant at) {
        return claimForRecovery(row.getUserId(), row.getRequestId(), row.getResourceType(), row.getResourceId(), at);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    void completeRecovery(QuotaCompensationJpaEntity candidate, UUID token, Instant at) {
        newTransaction.executeWithoutResult(status -> repository.findForUpdateByUserIdAndRequestIdAndResourceTypeAndResourceId(
                        candidate.getUserId(), candidate.getRequestId(), candidate.getResourceType(), candidate.getResourceId())
                .filter(row -> row.owns(token))
                .ifPresent(row -> { row.completed(at); repository.save(row); }));
    }
}
