CREATE TABLE review_completed_sessions (
 session_id uuid PRIMARY KEY,
 learning_relationship_id uuid NOT NULL,
 learner_user_id uuid NOT NULL,
 tutor_user_id uuid NOT NULL,
 completed_at timestamptz NOT NULL,
 event_version integer NOT NULL CHECK (event_version = 1)
);
CREATE INDEX idx_review_completed_relationship ON review_completed_sessions(learning_relationship_id);
