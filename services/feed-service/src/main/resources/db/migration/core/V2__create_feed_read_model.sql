CREATE TABLE feed_items (
    id UUID PRIMARY KEY,
    item_type VARCHAR(32) NOT NULL,
    source_id UUID NOT NULL,
    author_user_id UUID NOT NULL,
    source_status VARCHAR(32),
    visibility_status VARCHAR(32) NOT NULL,
    payload JSONB NOT NULL,
    source_version BIGINT,
    published_at TIMESTAMPTZ(0) NOT NULL,
    source_updated_at TIMESTAMPTZ(0),
    created_at TIMESTAMPTZ(0) NOT NULL,
    updated_at TIMESTAMPTZ(0) NOT NULL,
    CONSTRAINT feed_items_item_type_check CHECK (item_type IN ('SOCIAL_POST', 'TUTORING_OPPORTUNITY')),
    CONSTRAINT feed_items_visibility_status_check CHECK (visibility_status IN ('VISIBLE', 'HIDDEN', 'REMOVED')),
    CONSTRAINT feed_items_item_type_source_id_unique UNIQUE (item_type, source_id)
);

CREATE INDEX feed_items_author_user_id_index ON feed_items (author_user_id);
CREATE INDEX feed_items_visibility_status_published_at_index
    ON feed_items (visibility_status, published_at DESC, id DESC);
CREATE INDEX feed_items_author_user_id_visibility_status_published_at_index
    ON feed_items (author_user_id, visibility_status, published_at DESC, id DESC);
CREATE INDEX feed_items_item_type_visibility_status_published_at_index
    ON feed_items (item_type, visibility_status, published_at DESC, id DESC);

COMMENT ON TABLE feed_items IS 'Rebuildable Feed card projection. Source of truth remains with Social Content or Marketplace.';
COMMENT ON COLUMN feed_items.author_user_id IS 'Logical Identity user id; intentionally has no cross-service foreign key.';
COMMENT ON COLUMN feed_items.payload IS 'Small JSONB card snapshot. Full item details remain in the source service.';

CREATE TABLE feed_following_projection (
    follower_user_id UUID NOT NULL,
    followed_user_id UUID NOT NULL,
    followed_at TIMESTAMPTZ(0) NOT NULL,
    source_version BIGINT,
    updated_at TIMESTAMPTZ(0) NOT NULL,
    PRIMARY KEY (follower_user_id, followed_user_id),
    CONSTRAINT feed_following_projection_no_self_follow CHECK (follower_user_id <> followed_user_id)
);

CREATE INDEX feed_following_projection_followed_user_id_index
    ON feed_following_projection (followed_user_id);

COMMENT ON TABLE feed_following_projection IS 'Local, rebuildable Social Graph projection for feed ranking; user ids are logical references only.';
