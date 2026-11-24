-- External identifiers are logical references; never cross-service foreign keys.
CREATE TABLE reviews (
 id uuid PRIMARY KEY,
 learning_relationship_id uuid NOT NULL UNIQUE,
 learner_user_id uuid NOT NULL,
 tutor_user_id uuid NOT NULL,
 rating smallint NOT NULL CHECK (rating BETWEEN 1 AND 5),
 comment text,
 status varchar(32) NOT NULL CHECK (status IN ('VISIBLE','HIDDEN')),
 created_at timestamptz NOT NULL,
 updated_at timestamptz NOT NULL,
 CHECK (learner_user_id <> tutor_user_id),
 CHECK (comment IS NULL OR length(comment) <= 10000),
 CHECK (updated_at >= created_at)
);
CREATE INDEX idx_reviews_learner ON reviews(learner_user_id);
CREATE INDEX idx_reviews_tutor ON reviews(tutor_user_id);
CREATE INDEX idx_reviews_status ON reviews(status);
CREATE INDEX idx_reviews_tutor_status ON reviews(tutor_user_id,status);
CREATE INDEX idx_reviews_tutor_created ON reviews(tutor_user_id,created_at DESC,id DESC);
CREATE TABLE tutor_reputation_summaries (
 tutor_user_id uuid PRIMARY KEY,
 average_rating decimal(3,2) NOT NULL CHECK (average_rating BETWEEN 0 AND 5),
 review_count int NOT NULL CHECK (review_count >= 0),
 updated_at timestamptz NOT NULL
);
CREATE INDEX idx_reputation_average ON tutor_reputation_summaries(average_rating);
CREATE INDEX idx_reputation_count ON tutor_reputation_summaries(review_count);
