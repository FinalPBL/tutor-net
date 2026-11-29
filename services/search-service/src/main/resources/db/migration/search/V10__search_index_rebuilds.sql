CREATE TABLE search_index_rebuilds (
    id uuid PRIMARY KEY,
    index_type varchar(50) NOT NULL CHECK (index_type IN ('TUTORS', 'OPPORTUNITIES')),
    source_index varchar(150),
    target_index varchar(150) NOT NULL,
    status varchar(30) NOT NULL CHECK (status IN ('QUEUED','RUNNING','VERIFYING','SWITCHING','SUCCEEDED','FAILED')),
    processed_documents bigint NOT NULL DEFAULT 0 CHECK (processed_documents >= 0),
    failed_documents bigint NOT NULL DEFAULT 0 CHECK (failed_documents >= 0),
    started_at timestamptz,
    completed_at timestamptz,
    error_message text,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    CONSTRAINT rebuild_terminal_time CHECK ((status IN ('SUCCEEDED','FAILED')) = (completed_at IS NOT NULL)),
    CONSTRAINT rebuild_time_order CHECK (completed_at IS NULL OR completed_at >= created_at)
);
CREATE INDEX search_index_rebuilds_type_idx ON search_index_rebuilds(index_type);
CREATE INDEX search_index_rebuilds_status_idx ON search_index_rebuilds(status);
CREATE INDEX search_index_rebuilds_created_idx ON search_index_rebuilds(created_at);
CREATE UNIQUE INDEX search_index_rebuilds_one_active_idx ON search_index_rebuilds(index_type)
    WHERE status IN ('QUEUED','RUNNING','VERIFYING','SWITCHING');
