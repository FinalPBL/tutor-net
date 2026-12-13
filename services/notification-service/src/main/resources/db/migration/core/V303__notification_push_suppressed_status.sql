ALTER TABLE notification_push_deliveries
    DROP CONSTRAINT IF EXISTS notification_push_deliveries_status_check;

ALTER TABLE notification_push_deliveries
    ADD CONSTRAINT notification_push_deliveries_status_check
        CHECK (status IN ('PENDING', 'PROCESSING', 'RETRY', 'ACCEPTED', 'NO_DEVICES', 'SUPPRESSED', 'DEAD'));
