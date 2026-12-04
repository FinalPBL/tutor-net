CREATE TABLE skill_search_tutor_revision (
    tutor_user_id UUID PRIMARY KEY,
    revision BIGINT NOT NULL CHECK (revision > 0)
);
