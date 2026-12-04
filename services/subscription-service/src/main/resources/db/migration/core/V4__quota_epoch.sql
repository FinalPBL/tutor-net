ALTER TABLE subscription_accounts
    ADD COLUMN quota_epoch_id UUID;

ALTER TABLE subscription_quota_consumptions
    ADD COLUMN quota_epoch_id UUID;
