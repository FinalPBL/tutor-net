CREATE TABLE follows (
    follower_user_id UUID NOT NULL,
    followed_user_id UUID NOT NULL,
    created_at TIMESTAMPTZ(0) NOT NULL,
    CONSTRAINT pk_follows PRIMARY KEY (follower_user_id, followed_user_id),
    CONSTRAINT ck_follows_not_self CHECK (follower_user_id <> followed_user_id)
);

CREATE INDEX idx_follows_followed_user_id ON follows (followed_user_id);
CREATE INDEX idx_follows_follower_created_at ON follows (follower_user_id, created_at DESC);
CREATE INDEX idx_follows_followed_created_at ON follows (followed_user_id, created_at DESC);

COMMENT ON TABLE follows IS
    'Authoritative directional social follow relationship. User IDs are logical references to Identity Service; no cross-service foreign key.';

CREATE TABLE connections (
    user_a_id UUID NOT NULL,
    user_b_id UUID NOT NULL,
    created_at TIMESTAMPTZ(0) NOT NULL,
    CONSTRAINT pk_connections PRIMARY KEY (user_a_id, user_b_id),
    CONSTRAINT ck_connections_canonical_pair CHECK (user_a_id < user_b_id)
);

CREATE INDEX idx_connections_user_b_id ON connections (user_b_id);

COMMENT ON TABLE connections IS
    'Derived symmetric relationship created when both directional follows exist. Store only the canonical user_a_id < user_b_id pair; no FK to follows or Identity Service.';
