-- Notification inbox (ERD: tutor-net-notification-service). recipient_user_id references an Identity user and
-- source_event_id the event that caused the notification: logical references only, no cross-service foreign keys.
-- push_endpoints / push_deliveries from the ERD come with FCM push.

CREATE TABLE notifications (
    id UUID PRIMARY KEY,
    recipient_user_id UUID NOT NULL,
    notification_type VARCHAR(64) NOT NULL,
    title VARCHAR(255) NOT NULL,
    body VARCHAR(1000) NOT NULL,
    payload JSONB NOT NULL,
    source_service VARCHAR(100) NOT NULL,
    source_event_type VARCHAR(150) NOT NULL,
    source_event_id UUID NOT NULL,
    read_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    -- Kafka delivers at least once: a redelivered event must not create a second notification.
    CONSTRAINT uq_notification_source UNIQUE (source_event_id, recipient_user_id, notification_type)
);

CREATE INDEX idx_notifications_inbox ON notifications (recipient_user_id, created_at DESC);
CREATE INDEX idx_notifications_unread ON notifications (recipient_user_id) WHERE read_at IS NULL;
