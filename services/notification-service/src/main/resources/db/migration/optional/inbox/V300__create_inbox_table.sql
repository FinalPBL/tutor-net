CREATE TABLE IF NOT EXISTS platform_inbox_event (
    id VARCHAR(200) PRIMARY KEY,
    consumer VARCHAR(120) NOT NULL,
    event_id VARCHAR(80) NOT NULL,
    processed_at TIMESTAMPTZ NOT NULL
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_platform_inbox_consumer_event
    ON platform_inbox_event (consumer, event_id);
CREATE INDEX IF NOT EXISTS idx_platform_inbox_processed_at
    ON platform_inbox_event (processed_at);
