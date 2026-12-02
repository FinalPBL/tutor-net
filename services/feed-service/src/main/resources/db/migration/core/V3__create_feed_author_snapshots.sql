CREATE TABLE feed_author_snapshots (
    author_user_id UUID PRIMARY KEY,
    payload JSONB NOT NULL,
    source_updated_at TIMESTAMPTZ NOT NULL
);
