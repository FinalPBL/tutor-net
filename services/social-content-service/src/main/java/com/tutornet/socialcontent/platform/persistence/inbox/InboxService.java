package com.tutornet.socialcontent.platform.persistence.inbox;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataIntegrityViolationException;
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
        if (repository.existsById(id)) {
            return false;
        }

        try {
            repository.saveAndFlush(new InboxEventJpaEntity(id, consumer, eventId.toString(), clock.instant()));
        } catch (DataIntegrityViolationException ex) {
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
