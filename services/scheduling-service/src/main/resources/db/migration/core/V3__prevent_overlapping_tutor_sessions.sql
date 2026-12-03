CREATE EXTENSION IF NOT EXISTS btree_gist;

ALTER TABLE scheduling_sessions
    ADD CONSTRAINT ex_scheduling_sessions_tutor_time
    EXCLUDE USING gist (
        tutor_user_id WITH =,
        tstzrange(starts_at, ends_at, '[)') WITH &&
    )
    WHERE (status IN ('REQUESTED', 'CONFIRMED', 'COMPLETED', 'DISPUTED'));
