package com.tutornet.identity.platform.persistence.inbox;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(prefix = "platform.messaging.inbox", name = "enabled", havingValue = "true")
public class InboxService {
    private final InboxEventRepository repository;
    private final Clock clock;

    public InboxService(InboxEventRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional
    public boolean executeOnce(String consumer, UUID eventId, Runnable action) {
        String id = consumer + ":" + eventId;
        // Claim and action share this transaction: failed actions roll back the claim too.
        if (repository.insertIfAbsent(id, consumer, eventId.toString(), clock.instant()) == 0) {
            return false;
        }

        action.run();
        return true;
    }

    @Transactional
    public int purgeProcessedOlderThan(Duration duration) {
        Instant cutoff = clock.instant().minus(duration);
        return repository.deleteByProcessedAtBefore(cutoff);
    }
}
