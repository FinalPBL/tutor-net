ALTER TABLE subscription_quota_consumptions
    ALTER COLUMN consumed_at DROP NOT NULL,
    ADD COLUMN cancelled_at TIMESTAMPTZ;

ALTER TABLE subscription_quota_consumptions
    ADD CONSTRAINT subscription_quota_consumptions_terminal_state
    CHECK ((consumed_at IS NOT NULL AND cancelled_at IS NULL)
        OR (consumed_at IS NULL AND cancelled_at IS NOT NULL));
