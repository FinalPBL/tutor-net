CREATE TABLE post_visibility_hides (
    viewer_user_id UUID NOT NULL,
    post_id UUID NOT NULL REFERENCES posts(id) ON DELETE CASCADE,
    PRIMARY KEY (viewer_user_id, post_id)
);

CREATE INDEX post_visibility_hides_post_id_index ON post_visibility_hides (post_id);
