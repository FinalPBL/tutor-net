CREATE TABLE scheduling_availability (
    id UUID PRIMARY KEY,
    tutor_user_id UUID NOT NULL,
    starts_at TIMESTAMPTZ NOT NULL,
    ends_at TIMESTAMPTZ NOT NULL,
    time_zone VARCHAR(64) NOT NULL,
    status VARCHAR(16) NOT NULL,
    CONSTRAINT scheduling_availability_time_ck CHECK (ends_at > starts_at),
    CONSTRAINT scheduling_availability_status_ck CHECK (status IN ('ACTIVE', 'CANCELLED'))
);

CREATE INDEX idx_scheduling_availability_tutor_time
    ON scheduling_availability (tutor_user_id, starts_at, id);

CREATE TABLE scheduling_sessions (
    id UUID PRIMARY KEY,
    relationship_id UUID NOT NULL,
    availability_id UUID NOT NULL REFERENCES scheduling_availability(id),
    learner_user_id UUID NOT NULL,
    tutor_user_id UUID NOT NULL,
    starts_at TIMESTAMPTZ NOT NULL,
    ends_at TIMESTAMPTZ NOT NULL,
    time_zone VARCHAR(64) NOT NULL,
    status VARCHAR(16) NOT NULL,
    learner_completed BOOLEAN NOT NULL DEFAULT FALSE,
    tutor_completed BOOLEAN NOT NULL DEFAULT FALSE,
    cancellation_actor_id UUID,
    cancelled_at TIMESTAMPTZ,
    cancellation_reason VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT scheduling_sessions_time_ck CHECK (ends_at > starts_at),
    CONSTRAINT scheduling_sessions_participants_ck CHECK (learner_user_id <> tutor_user_id),
    CONSTRAINT scheduling_sessions_status_ck CHECK (status IN ('REQUESTED', 'CONFIRMED', 'CANCELLED', 'COMPLETED', 'DISPUTED')),
    CONSTRAINT scheduling_sessions_cancel_audit_ck CHECK (
        status <> 'CANCELLED' OR (cancellation_actor_id IS NOT NULL AND cancelled_at IS NOT NULL)
    )
);

CREATE UNIQUE INDEX uq_scheduling_active_slot
    ON scheduling_sessions (availability_id)
    WHERE status IN ('REQUESTED', 'CONFIRMED', 'COMPLETED', 'DISPUTED');

CREATE INDEX idx_scheduling_sessions_learner_time
    ON scheduling_sessions (learner_user_id, starts_at, id);

CREATE INDEX idx_scheduling_sessions_tutor_time
    ON scheduling_sessions (tutor_user_id, starts_at, id);

CREATE INDEX idx_scheduling_sessions_relationship
    ON scheduling_sessions (relationship_id, status);
