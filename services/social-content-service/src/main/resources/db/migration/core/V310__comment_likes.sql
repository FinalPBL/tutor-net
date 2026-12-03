CREATE TABLE comment_likes (
    comment_id UUID NOT NULL REFERENCES comments(id) ON DELETE CASCADE,
    user_id UUID NOT NULL,
    created_at TIMESTAMPTZ(0) NOT NULL,
    PRIMARY KEY (comment_id, user_id)
);

CREATE INDEX comment_likes_user_id_index ON comment_likes (user_id);
