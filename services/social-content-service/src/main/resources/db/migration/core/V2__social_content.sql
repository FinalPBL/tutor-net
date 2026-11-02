CREATE TABLE posts (
    id UUID PRIMARY KEY,
    author_user_id UUID NOT NULL,
    content TEXT NOT NULL,
    image_object_key VARCHAR(512),
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ(0) NOT NULL,
    updated_at TIMESTAMPTZ(0) NOT NULL,
    CONSTRAINT posts_status_check CHECK (status IN ('ACTIVE', 'HIDDEN')),
    CONSTRAINT posts_content_nonblank CHECK (length(btrim(content)) > 0)
);
CREATE INDEX posts_author_user_id_index ON posts(author_user_id);
CREATE INDEX posts_status_index ON posts(status);
CREATE INDEX posts_status_created_at_index ON posts(status, created_at DESC);
CREATE INDEX posts_author_user_id_created_at_index ON posts(author_user_id, created_at DESC);
COMMENT ON TABLE posts IS 'General social posts. One optional MinIO image; user references are logical and have no cross-service FK.';

CREATE TABLE comments (
    id UUID PRIMARY KEY,
    post_id UUID NOT NULL REFERENCES posts(id) ON DELETE CASCADE,
    author_user_id UUID NOT NULL,
    content TEXT NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ(0) NOT NULL,
    updated_at TIMESTAMPTZ(0) NOT NULL,
    CONSTRAINT comments_status_check CHECK (status IN ('ACTIVE', 'HIDDEN')),
    CONSTRAINT comments_content_nonblank CHECK (length(btrim(content)) > 0)
);
CREATE INDEX comments_post_id_index ON comments(post_id);
CREATE INDEX comments_author_user_id_index ON comments(author_user_id);
CREATE INDEX comments_status_index ON comments(status);
CREATE INDEX comments_post_id_created_at_index ON comments(post_id, created_at DESC);
COMMENT ON TABLE comments IS 'Flat comments on a general social post; nested replies are not modeled.';

CREATE TABLE post_likes (
    post_id UUID NOT NULL REFERENCES posts(id) ON DELETE CASCADE,
    user_id UUID NOT NULL,
    created_at TIMESTAMPTZ(0) NOT NULL,
    PRIMARY KEY (post_id, user_id)
);
CREATE INDEX post_likes_user_id_index ON post_likes(user_id);
CREATE INDEX post_likes_post_id_created_at_index ON post_likes(post_id, created_at DESC);
COMMENT ON TABLE post_likes IS 'One like per user and post; deleting an existing like toggles it off.';
