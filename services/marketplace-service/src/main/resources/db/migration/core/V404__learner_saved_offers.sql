-- A learner may save tutor applications on their own request. The offer ID is the stable key.
CREATE TABLE learner_saved_offers (
    learner_user_id UUID NOT NULL,
    offer_id UUID NOT NULL REFERENCES tutor_offers (id) ON DELETE CASCADE,
    saved_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_learner_saved_offers PRIMARY KEY (learner_user_id, offer_id)
);
CREATE INDEX idx_learner_saved_offers_order ON learner_saved_offers (learner_user_id, saved_at DESC, offer_id DESC);
