package com.tutornet.socialcontent.platform.persistence.outbox;

import com.tutornet.socialcontent.platform.messaging.KafkaEventPublisher;
import java.time.Duration;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Polls claimed records, performs Kafka I/O outside the claiming transaction, then fences state transitions by token. */
@Component
@ConditionalOnProperty(prefix = "platform.messaging.outbox", name = "enabled", havingValue = "true")
public class OutboxPublisherJob {
    private static final Duration CLAIM_LEASE = Duration.ofMinutes(5);

    private final OutboxPersistenceService outboxPersistenceService;
    private final ObjectProvider<KafkaEventPublisher> kafkaEventPublisherProvider;

    public OutboxPublisherJob(
            OutboxPersistenceService outboxPersistenceService,
            ObjectProvider<KafkaEventPublisher> kafkaEventPublisherProvider) {
        this.outboxPersistenceService = outboxPersistenceService;
        this.kafkaEventPublisherProvider = kafkaEventPublisherProvider;
    }

    @Scheduled(fixedDelayString = "${platform.messaging.outbox.poll-interval:1000}")
    public void publishBatch() {
        outboxPersistenceService.recoverAbandoned(CLAIM_LEASE);

        KafkaEventPublisher publisher = kafkaEventPublisherProvider.getIfAvailable();
        if (publisher == null) {
            return;
        }

        List<OutboxEventJpaEntity> batch = outboxPersistenceService.claimBatch(100, CLAIM_LEASE);
        for (OutboxEventJpaEntity row : batch) {
            try {
                publisher.publishRaw(row.getTopic(), row.getMessageKey(), row.getPayload());
                outboxPersistenceService.markPublished(row.getId(), row.getClaimToken());
            } catch (Exception ex) {
                String error = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
                outboxPersistenceService.markFailed(row.getId(), row.getClaimToken(), error, row.getMaxAttempts());
            }
        }
    }
}
