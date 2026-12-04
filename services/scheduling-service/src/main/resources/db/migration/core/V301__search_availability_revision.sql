CREATE TABLE IF NOT EXISTS scheduling_search_revisions (
    tutor_user_id UUID PRIMARY KEY,
    revision BIGINT NOT NULL CHECK (revision > 0)
);
