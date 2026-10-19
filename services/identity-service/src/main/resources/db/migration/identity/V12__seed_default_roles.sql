INSERT INTO roles (id, code, name, description, created_at, updated_at)
VALUES
    (gen_random_uuid(), 'ADMIN', 'Administrator', NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    (gen_random_uuid(), 'TUTOR', 'Tutor', NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    (gen_random_uuid(), 'LEARNER', 'Learner', NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);
