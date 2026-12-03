-- No user/account or Profile event exists until the mailbox owner chooses a password.
-- No FK: these rows also enforce an equal cooldown for already registered addresses.
CREATE TABLE identity_pending_registrations (
    token_hash VARCHAR(64) PRIMARY KEY,
    email VARCHAR(320) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    consumed BOOLEAN NOT NULL DEFAULT FALSE
);
CREATE INDEX idx_identity_registration_email ON identity_pending_registrations(email, created_at);
CREATE INDEX idx_identity_registration_expiry ON identity_pending_registrations(expires_at);

-- Old verification links must not activate preselected (potentially attacker-owned) passwords.
-- Legacy users recover via a fresh registration-completion link or password reset.
UPDATE identity_action_tokens SET consumed=TRUE WHERE purpose='VERIFY_EMAIL' AND NOT consumed;
