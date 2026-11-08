-- Forward-only additions required by Skill Service SRS v1.0.
ALTER TABLE grades ADD COLUMN sort_order INTEGER NOT NULL DEFAULT 0;
CREATE INDEX idx_grades_sort_order ON grades(sort_order, code);

CREATE TABLE skill_relationships (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    source_skill_id UUID NOT NULL REFERENCES skills(id) ON DELETE CASCADE,
    target_skill_id UUID NOT NULL REFERENCES skills(id) ON DELETE CASCADE,
    relationship_type VARCHAR(32) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_skill_relationship_distinct CHECK (source_skill_id <> target_skill_id),
    CONSTRAINT uq_skill_relationship UNIQUE (source_skill_id, target_skill_id, relationship_type)
);
CREATE INDEX idx_skill_relationships_source ON skill_relationships(source_skill_id);
CREATE INDEX idx_skill_relationships_target ON skill_relationships(target_skill_id);
