-- Tutoring Marketplace business schema (ERD: tutor-net-tutoring-marketplace-service).
-- learner_user_id / tutor_user_id reference Identity users; subject_id / grade_id reference Skill.
-- Those are logical references only: no cross-service foreign keys.

CREATE TABLE tutoring_opportunities (
    id UUID PRIMARY KEY,
    learner_user_id UUID NOT NULL,
    subject_id UUID NOT NULL,
    grade_id UUID NOT NULL,
    title VARCHAR(255) NOT NULL,
    description TEXT NOT NULL,
    teaching_mode VARCHAR(32) NOT NULL,
    province VARCHAR(100),
    district VARCHAR(100),
    online_platform VARCHAR(255),
    sessions_per_week INT,
    tutor_requirements TEXT,
    fee_amount NUMERIC(12, 2),
    fee_unit VARCHAR(32),
    fee_negotiable BOOLEAN NOT NULL DEFAULT FALSE,
    expected_start_date DATE,
    status VARCHAR(32) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_opportunity_status CHECK (status IN ('OPEN', 'CLOSED', 'CANCELLED')),
    CONSTRAINT ck_opportunity_teaching_mode CHECK (teaching_mode IN ('ONLINE', 'OFFLINE', 'BOTH')),
    CONSTRAINT ck_opportunity_fee_unit CHECK (fee_unit IS NULL OR fee_unit IN ('HOUR', 'SESSION', 'MONTH')),
    CONSTRAINT ck_opportunity_fee_amount CHECK (fee_amount IS NULL OR fee_amount >= 0),
    CONSTRAINT ck_opportunity_sessions_per_week CHECK (sessions_per_week IS NULL OR sessions_per_week > 0)
);
CREATE INDEX idx_opportunities_learner ON tutoring_opportunities (learner_user_id, created_at);
CREATE INDEX idx_opportunities_status ON tutoring_opportunities (status, created_at);
CREATE INDEX idx_opportunities_subject_grade ON tutoring_opportunities (subject_id, grade_id);
CREATE INDEX idx_opportunities_grade ON tutoring_opportunities (grade_id);
CREATE INDEX idx_opportunities_teaching_mode ON tutoring_opportunities (teaching_mode);
CREATE INDEX idx_opportunities_location ON tutoring_opportunities (province, district);
CREATE INDEX idx_opportunities_fee ON tutoring_opportunities (fee_unit, fee_amount);

-- Learner's preferred time windows: matching criteria, not actual schedules (those belong to Scheduling).
CREATE TABLE tutoring_opportunity_time_preferences (
    id UUID PRIMARY KEY,
    opportunity_id UUID NOT NULL REFERENCES tutoring_opportunities (id) ON DELETE CASCADE,
    day_of_week VARCHAR(16) NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_time_preference UNIQUE (opportunity_id, day_of_week, start_time, end_time),
    CONSTRAINT ck_time_preference_window CHECK (start_time < end_time),
    CONSTRAINT ck_time_preference_day CHECK (
        day_of_week IN ('MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'))
);
CREATE INDEX idx_time_preferences_opportunity ON tutoring_opportunity_time_preferences (opportunity_id);
CREATE INDEX idx_time_preferences_day ON tutoring_opportunity_time_preferences (day_of_week);

-- A tutor applies at most once per opportunity.
CREATE TABLE tutor_offers (
    id UUID PRIMARY KEY,
    opportunity_id UUID NOT NULL REFERENCES tutoring_opportunities (id),
    tutor_user_id UUID NOT NULL,
    message TEXT,
    status VARCHAR(32) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_offer_opportunity_tutor UNIQUE (opportunity_id, tutor_user_id),
    CONSTRAINT ck_offer_status CHECK (status IN ('PENDING', 'ACCEPTED', 'REJECTED'))
);
CREATE INDEX idx_offers_opportunity_status ON tutor_offers (opportunity_id, status);
CREATE INDEX idx_offers_tutor_status ON tutor_offers (tutor_user_id, status);
CREATE INDEX idx_offers_status ON tutor_offers (status);
-- At most one accepted offer per opportunity, even under concurrent accepts.
CREATE UNIQUE INDEX uq_offer_one_accepted ON tutor_offers (opportunity_id) WHERE status = 'ACCEPTED';

-- Created when a learner accepts an offer. Not a social connection.
-- The opportunity is reachable via accepted_offer_id, so it is not stored again here.
CREATE TABLE learning_relationships (
    id UUID PRIMARY KEY,
    learner_user_id UUID NOT NULL,
    tutor_user_id UUID NOT NULL,
    accepted_offer_id UUID NOT NULL UNIQUE REFERENCES tutor_offers (id),
    created_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_relationships_learner ON learning_relationships (learner_user_id, created_at);
CREATE INDEX idx_relationships_tutor ON learning_relationships (tutor_user_id, created_at);
