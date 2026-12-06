CREATE TABLE social_graph_edge_revision (
    edge_type TEXT NOT NULL,
    user_a_id UUID NOT NULL,
    user_b_id UUID NOT NULL,
    revision BIGINT NOT NULL CHECK (revision > 0),
    edge_exists BOOLEAN NOT NULL,
    CONSTRAINT pk_social_graph_edge_revision PRIMARY KEY (edge_type, user_a_id, user_b_id),
    CONSTRAINT ck_social_graph_edge_revision_type CHECK (edge_type IN ('FOLLOW', 'CONNECTION')),
    CONSTRAINT ck_social_graph_edge_revision_distinct_users CHECK (user_a_id <> user_b_id),
    CONSTRAINT ck_social_graph_edge_revision_canonical_connection
        CHECK (edge_type <> 'CONNECTION' OR user_a_id < user_b_id)
);

INSERT INTO social_graph_edge_revision (edge_type, user_a_id, user_b_id, revision, edge_exists)
SELECT 'FOLLOW', follower_user_id, followed_user_id, 1, TRUE
FROM follows
UNION ALL
SELECT 'CONNECTION', user_a_id, user_b_id, 1, TRUE
FROM connections;

COMMENT ON TABLE social_graph_edge_revision IS
    'Authoritative monotonic revision and retained existence state for each projected social graph edge.';
