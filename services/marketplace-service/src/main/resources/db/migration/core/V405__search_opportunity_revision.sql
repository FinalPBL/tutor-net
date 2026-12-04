CREATE TABLE marketplace_search_opportunity_revision (
    opportunity_id UUID PRIMARY KEY,
    revision BIGINT NOT NULL CHECK (revision > 0)
);
