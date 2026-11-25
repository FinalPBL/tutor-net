-- Skill Service Core Business Schema Baseline
-- Includes: subjects, grades, skills (independent), subject_skills (N-N), and tutor capabilities.

CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- 1. Table: subjects
CREATE TABLE subjects (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code VARCHAR(64) NOT NULL UNIQUE,
    name VARCHAR(150) NOT NULL,
    description TEXT,
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_subjects_status ON subjects(status);
CREATE INDEX idx_subjects_name ON subjects(name);

-- 2. Table: grades
CREATE TABLE grades (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code VARCHAR(64) NOT NULL UNIQUE,
    name VARCHAR(100) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_grades_status ON grades(status);

-- 3. Table: skills (independent competency/badge)
CREATE TABLE skills (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name VARCHAR(150) NOT NULL,
    description TEXT,
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_skills_status ON skills(status);
CREATE INDEX idx_skills_name ON skills(name);

-- 4. Table: subject_skills (N-N mapping linking skills to applicable subjects)
CREATE TABLE subject_skills (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    subject_id UUID NOT NULL REFERENCES subjects(id) ON DELETE CASCADE,
    skill_id UUID NOT NULL REFERENCES skills(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_subject_skill UNIQUE (subject_id, skill_id)
);
CREATE INDEX idx_subject_skills_subject ON subject_skills(subject_id);
CREATE INDEX idx_subject_skills_skill ON subject_skills(skill_id);

-- 5. Table: tutor_teaching_capabilities (stores TeachingPair: Subject + Grade per Tutor)
CREATE TABLE tutor_teaching_capabilities (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tutor_user_id UUID NOT NULL, -- Logical reference to Identity/User
    subject_id UUID NOT NULL REFERENCES subjects(id) ON DELETE CASCADE,
    grade_id UUID NOT NULL REFERENCES grades(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_tutor_capability UNIQUE (tutor_user_id, subject_id, grade_id)
);
CREATE INDEX idx_tutor_cap_tutor ON tutor_teaching_capabilities(tutor_user_id);
CREATE INDEX idx_tutor_cap_subject_grade ON tutor_teaching_capabilities(subject_id, grade_id);

-- 6. Table: tutor_skills (stores verified skills/certifications per Tutor)
CREATE TABLE tutor_skills (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tutor_user_id UUID NOT NULL, -- Logical reference to Identity/User
    skill_id UUID NOT NULL REFERENCES skills(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_tutor_skill UNIQUE (tutor_user_id, skill_id)
);
CREATE INDEX idx_tutor_skills_tutor ON tutor_skills(tutor_user_id);
CREATE INDEX idx_tutor_skills_skill ON tutor_skills(skill_id);
