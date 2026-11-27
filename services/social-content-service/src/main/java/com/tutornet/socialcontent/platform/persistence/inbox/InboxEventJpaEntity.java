package com.tutornet.socialcontent.platform.persistence.inbox;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;

@Entity
@Table(
        name = "platform_inbox_event",
        uniqueConstraints = {
            @UniqueConstraint(
                    name = "uq_platform_inbox_consumer_event",
                    columnNames = {"consumer", "event_id"})
        })
public class InboxEventJpaEntity {
    @Id
    @Column(length = 200)
    private String id;

    @Column(nullable = false, length = 120)
    private String consumer;

    @Column(name = "event_id", nullable = false, length = 80)
    private String eventId;

    @Column(nullable = false)
    private Instant processedAt;

    protected InboxEventJpaEntity() {}

    public InboxEventJpaEntity(String id, String consumer, String eventId, Instant processedAt) {
        this.id = id;
        this.consumer = consumer;
        this.eventId = eventId;
        this.processedAt = processedAt;
    }

    public String getId() {
        return id;
    }

    public String getConsumer() {
        return consumer;
    }

    public String getEventId() {
        return eventId;
    }

    public Instant getProcessedAt() {
        return processedAt;
    }
}
