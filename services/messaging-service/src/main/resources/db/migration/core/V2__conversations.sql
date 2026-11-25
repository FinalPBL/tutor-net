-- 1:1 conversations (ERD: tutor-net-messaging-service). Messages and read state live in Firestore (ADR 0002), so
-- the ERD's message, device and key-envelope tables are not created. User ids reference Identity users: logical
-- references only, no cross-service foreign keys.

CREATE TABLE conversations (
    id UUID PRIMARY KEY,
    participant_a_user_id UUID NOT NULL,
    participant_b_user_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    -- One conversation per pair (BR-MS-01): stored ordered so (A,B) and (B,A) collide.
    CONSTRAINT ck_conversation_order CHECK (participant_a_user_id < participant_b_user_id),
    CONSTRAINT uq_conversation_pair UNIQUE (participant_a_user_id, participant_b_user_id)
);

CREATE INDEX idx_conversations_b ON conversations (participant_b_user_id);
