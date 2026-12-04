ALTER TABLE tutor_reputation_summaries
    ADD COLUMN IF NOT EXISTS search_revision BIGINT NOT NULL DEFAULT 0;
