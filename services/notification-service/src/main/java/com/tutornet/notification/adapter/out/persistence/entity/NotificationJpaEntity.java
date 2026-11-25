package com.tutornet.notification.adapter.out.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Read model of a notification row. Rows are inserted with a native ON CONFLICT query, see the repository. */
@Entity
@Table(name = "notifications")
public class NotificationJpaEntity {

    @Id
    public UUID id;

    @Column(name = "recipient_user_id", nullable = false)
    public UUID recipientUserId;

    @Column(name = "notification_type", nullable = false)
    public String type;

    @Column(nullable = false)
    public String title;

    @Column(nullable = false)
    public String body;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    public String payload;

    @Column(name = "source_service", nullable = false)
    public String sourceService;

    @Column(name = "source_event_type", nullable = false)
    public String sourceEventType;

    @Column(name = "source_event_id", nullable = false)
    public UUID sourceEventId;

    @Column(name = "read_at")
    public Instant readAt;

    @Column(name = "created_at", nullable = false)
    public Instant createdAt;

    protected NotificationJpaEntity() {}
}
