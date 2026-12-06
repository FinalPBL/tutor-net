package com.tutornet.marketplace.adapter.out.persistence;

import com.tutornet.marketplace.application.port.out.QuotaCompensationRecovery;
import com.tutornet.marketplace.application.port.out.QuotaEntitlementPort;
import com.tutornet.marketplace.domain.DomainException;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Component
public class JpaQuotaCompensationRecovery implements QuotaCompensationRecovery {
    private static final PageRequest RECOVERY_BATCH = PageRequest.of(0, 5);

    private final QuotaCompensationRepository repository;
    private final QuotaEntitlementPort quota;
    private final TransactionTemplate newTransaction;

    public JpaQuotaCompensationRecovery(
            QuotaCompensationRepository repository,
            QuotaEntitlementPort quota,
            PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.quota = quota;
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public UUID prepare(UUID userId, UUID requestId, String resourceType, UUID resourceId, Instant at) {
        if (repository.existsByUserIdAndRequestId(userId, requestId)) {
            throw DomainException.duplicate("Quota request is already recorded");
        }
        var row = repository.saveAndFlush(
                new QuotaCompensationJpaEntity(userId, requestId, resourceType, resourceId, at));
        return row.attemptToken();
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void markRemoteConsumed(
            UUID userId, UUID requestId, String resourceType, UUID resourceId, UUID attemptToken, Instant at) {
        repository
                .findForUpdateByUserIdAndRequestIdAndResourceTypeAndResourceId(
                        userId, requestId, resourceType, resourceId)
                .orElseThrow(() -> new IllegalStateException("Quota intent missing after remote consume"))
                .markRemoteConsumed(attemptToken, at);
    }

    @Override
    @Transactional
    public void markCommitted(
            UUID userId, UUID requestId, String resourceType, UUID resourceId, UUID attemptToken, Instant at) {
        repository
                .findForUpdateByUserIdAndRequestIdAndResourceTypeAndResourceId(
                        userId, requestId, resourceType, resourceId)
                .orElseThrow(() -> new IllegalStateException("Quota intent missing before local commit"))
                .markCommitted(attemptToken, at);
    }

    @Override
    public void recoverForUser(UUID userId, Instant at) {
        for (var candidate : repository.findRecoveryCandidates(
                userId, QuotaCompensationJpaEntity.Status.PENDING, at, RECOVERY_BATCH)) {
            UUID token = claimForRecovery(candidate, at);
            if (token == null) continue;
            try {
                // Uses only the current authenticated bearer; no token is stored in the journal.
                if (quota.compensate(
                        candidate.getUserId(),
                        candidate.getRequestId(),
                        candidate.getResourceType(),
                        candidate.getResourceId())) {
                    completeRecovery(candidate, token, at);
                }
            } catch (RuntimeException unavailable) {
                // Remain pending; the current authenticated bearer or remote state is not sufficient.
            }
        }
    }

    private UUID claimForRecovery(QuotaCompensationJpaEntity candidate, Instant at) {
        return newTransaction.execute(status -> {
            var row = repository
                    .findForUpdateByUserIdAndRequestIdAndResourceTypeAndResourceId(
                            candidate.getUserId(),
                            candidate.getRequestId(),
                            candidate.getResourceType(),
                            candidate.getResourceId())
                    .orElseThrow();
            if (row.committed()
                    || row.getStatus() == QuotaCompensationJpaEntity.Status.COMPLETED
                    || row.leaseActive(at)) return null;
            // Historical rows can share a Subscription request key without sharing a resource ID.
            if (row.attemptToken() == null
                    && repository.countByUserIdAndRequestId(row.getUserId(), row.getRequestId()) != 1) {
                return null;
            }
            row.claim(at);
            return row.attemptToken();
        });
    }

    private void completeRecovery(QuotaCompensationJpaEntity candidate, UUID token, Instant at) {
        newTransaction.executeWithoutResult(status -> repository
                .findForUpdateByUserIdAndRequestIdAndResourceTypeAndResourceId(
                        candidate.getUserId(),
                        candidate.getRequestId(),
                        candidate.getResourceType(),
                        candidate.getResourceId())
                .filter(row -> row.owns(token))
                .ifPresent(row -> row.completed(at)));
    }
}
