CREATE TABLE notification_push_devices (
 id uuid PRIMARY KEY,
 user_id uuid NOT NULL,
 token text NOT NULL,
 platform varchar(16) NOT NULL CHECK (platform IN ('ANDROID','IOS','WEB')),
 created_at timestamptz NOT NULL,
 updated_at timestamptz NOT NULL,
 CONSTRAINT uq_notification_push_device_token UNIQUE (token)
);
CREATE INDEX idx_notification_push_devices_user ON notification_push_devices(user_id);
